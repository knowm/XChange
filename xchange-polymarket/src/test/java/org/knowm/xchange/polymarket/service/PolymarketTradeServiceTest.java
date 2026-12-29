package org.knowm.xchange.polymarket.service;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.polymarket.PolymarketExchange;

/**
 * End-to-end tests of the signed-order place / cancel / query flow through the real REST stack
 * against a local WireMock server, verifying the request shapes (URL, {@code POLY_*} headers, JSON
 * body) and the L2 HMAC header signature. The EIP-712 signature itself is covered by {@link
 * org.knowm.xchange.polymarket.eip712.PolymarketEIP712SignerTest}.
 */
class PolymarketTradeServiceTest {

  /**
   * Private key 0x...01 — the well-known dummy secp256k1 test vector. Public knowledge, holds no
   * funds; never use outside tests. ADDRESS below is the address it derives to.
   */
  private static final String SIGNING_KEY =
      "0x0000000000000000000000000000000000000000000000000000000000000001";

  private static final String ADDRESS = "0x7e5f4552091a69125d5dfcb7b8c2659029395bdf";
  private static final String API_KEY = "11111111-2222-3333-4444-555555555555";

  /** URL-safe base64 of the dummy test secret {@code 0123456789abcdef0123456789abcdef}. */
  private static final String API_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  private static final String PASSPHRASE = "dummy-passphrase";
  private static final String TOKEN_ID =
      "21742635242834006530489945200236402324908953931649808801550993071375924765352";
  private static final CurrencyPair INSTRUMENT = new CurrencyPair("BTC-5M-UP", "USDC");

  private final ObjectMapper mapper = new ObjectMapper();
  private WireMockServer server;
  private PolymarketExchange exchange;
  private PolymarketTradeService tradeService;

  @BeforeEach
  void setUp() {
    server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    server.start();

    exchange = new PolymarketExchange();
    ExchangeSpecification spec = exchange.getDefaultExchangeSpecification();
    spec.setSslUri("http://localhost:" + server.port());
    spec.setApiKey(API_KEY);
    spec.setSecretKey(API_SECRET);
    spec.setPassword(PASSPHRASE);
    spec.setUserName(ADDRESS);
    spec.setExchangeSpecificParametersItem(PolymarketExchange.PARAM_SIGNING_KEY, SIGNING_KEY);
    spec.setExchangeSpecificParametersItem(
        PolymarketExchange.PARAM_GAMMA_API_URL, "http://localhost:" + server.port());
    Map<String, String> tokenIds = new HashMap<>();
    tokenIds.put(INSTRUMENT.toString(), TOKEN_ID);
    spec.setExchangeSpecificParametersItem(PolymarketExchange.PARAM_TOKEN_IDS, tokenIds);
    exchange.applySpecification(spec);

    tradeService = (PolymarketTradeService) exchange.getTradeService();
  }

  @AfterEach
  void tearDown() {
    server.stop();
  }

  @Test
  void placeLimitOrder_buildsSignedOrderAndPostsToClob() throws Exception {
    server.stubFor(
        post(urlEqualTo("/order"))
            .willReturn(okJson("{\"success\":true,\"orderID\":\"0x1234abcd\"}")));

    String orderId =
        tradeService.placeLimitOrder(
            new LimitOrder.Builder(OrderType.BID, INSTRUMENT)
                .originalAmount(new BigDecimal("10"))
                .limitPrice(new BigDecimal("0.42"))
                .build());
    assertThat(orderId).isEqualTo("0x1234abcd");

    List<LoggedRequest> requests = server.findAll(postRequestedFor(urlEqualTo("/order")));
    assertThat(requests).hasSize(1);
    LoggedRequest request = requests.get(0);

    assertThat(request.getHeader("POLY_ADDRESS")).isEqualTo(ADDRESS);
    assertThat(request.getHeader("POLY_API_KEY")).isEqualTo(API_KEY);
    assertThat(request.getHeader("POLY_PASSPHRASE")).isEqualTo(PASSPHRASE);
    assertThat(request.getHeader("POLY_TIMESTAMP")).isNotBlank();
    assertThat(request.getHeader("Content-Type")).contains("application/json");

    // The HMAC header must sign exactly what was sent: timestamp + POST + /order + body.
    String expectedSignature =
        PolymarketDigest.createInstance(API_SECRET)
            .digest(
                request.getHeader("POLY_TIMESTAMP"), "POST", "/order", request.getBodyAsString());
    assertThat(request.getHeader("POLY_SIGNATURE")).isEqualTo(expectedSignature);

    JsonNode root = mapper.readTree(request.getBodyAsString());
    assertThat(root.path("owner").asText()).isEqualTo(API_KEY);
    assertThat(root.path("orderType").asText()).isEqualTo("GTC");
    assertThat(root.path("postOnly").asBoolean()).isFalse();

    JsonNode order = root.path("order");
    assertThat(order.path("salt").isIntegralNumber()).isTrue();
    assertThat(order.path("maker").asText()).isEqualToIgnoringCase(ADDRESS);
    assertThat(order.path("signer").asText()).isEqualToIgnoringCase(ADDRESS);
    assertThat(order.path("taker").asText())
        .isEqualTo("0x0000000000000000000000000000000000000000");
    assertThat(order.path("tokenId").asText()).isEqualTo(TOKEN_ID);
    // 10 contracts x 0.42 USDC = 4.20 USDC = 4_200_000 at 6-decimal scale
    assertThat(order.path("makerAmount").asText()).isEqualTo("4200000");
    assertThat(order.path("takerAmount").asText()).isEqualTo("10000000");
    assertThat(order.path("expiration").asText()).isEqualTo("0");
    assertThat(order.path("nonce").asText()).isEqualTo("0");
    assertThat(order.path("feeRateBps").asText()).isEqualTo("0");
    assertThat(order.path("side").asText()).isEqualTo("BUY");
    assertThat(order.path("signatureType").asInt()).isEqualTo(0);
    String signature = order.path("signature").asText();
    assertThat(signature).startsWith("0x");
    assertThat(signature).hasSize(2 + 130); // 65 bytes as hex
  }

  @Test
  void placeLimitOrder_sellSideSwapsAmountsAndEncodesSell() throws Exception {
    server.stubFor(post(urlEqualTo("/order")).willReturn(okJson("{\"orderID\":\"abc\"}")));

    tradeService.placeLimitOrder(
        new LimitOrder.Builder(OrderType.ASK, INSTRUMENT)
            .originalAmount(new BigDecimal("7"))
            .limitPrice(new BigDecimal("0.60"))
            .build());

    JsonNode order = capturedOrder();
    // SELL: makerAmount is the tokens the maker gives, takerAmount the USDC received.
    assertThat(order.path("makerAmount").asText()).isEqualTo("7000000");
    assertThat(order.path("takerAmount").asText()).isEqualTo("4200000");
    assertThat(order.path("side").asText()).isEqualTo("SELL");
  }

  @Test
  void placeLimitOrder_roundsHalfUpToTheSixDecimalGrid() throws Exception {
    server.stubFor(post(urlEqualTo("/order")).willReturn(okJson("{\"orderID\":\"x\"}")));

    // 10 x 0.4255 = 4.255 USDC -> 4_255_000; and 7.1234567 tokens -> 7_123_457 (HALF_UP,
    // not truncation).
    tradeService.placeLimitOrder(
        new LimitOrder.Builder(OrderType.BID, INSTRUMENT)
            .originalAmount(new BigDecimal("10"))
            .limitPrice(new BigDecimal("0.4255"))
            .build());
    tradeService.placeLimitOrder(
        new LimitOrder.Builder(OrderType.ASK, INSTRUMENT)
            .originalAmount(new BigDecimal("7.1234567"))
            .limitPrice(new BigDecimal("0.50"))
            .build());

    List<LoggedRequest> requests = server.findAll(postRequestedFor(urlEqualTo("/order")));
    JsonNode buy = mapper.readTree(requests.get(0).getBodyAsString()).path("order");
    assertThat(buy.path("makerAmount").asText()).isEqualTo("4255000");
    assertThat(buy.path("takerAmount").asText()).isEqualTo("10000000");
    JsonNode sell = mapper.readTree(requests.get(1).getBodyAsString()).path("order");
    assertThat(sell.path("makerAmount").asText()).isEqualTo("7123457");
  }

  @Test
  void placeLimitOrder_venueRejection_throwsWithErrorMessage() {
    server.stubFor(
        post(urlEqualTo("/order"))
            .willReturn(okJson("{\"success\":false,\"errorMsg\":\"not enough balance\"}")));

    ExchangeException e =
        assertThrows(
            ExchangeException.class, () -> tradeService.placeLimitOrder(order("1", "0.5")));
    assertThat(e.getMessage()).contains("not enough balance");
  }

  @Test
  void placeLimitOrder_signingKeyDoesNotMatchAddress_throwsBeforeAnyHttpCall() {
    // Key 0x...02 is another well-known dummy vector; it derives to a different address, so
    // every signed order would be rejected by the venue's recover() check - fail loudly instead.
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(
            PolymarketExchange.PARAM_SIGNING_KEY,
            "0x0000000000000000000000000000000000000000000000000000000000000002");

    ExchangeSecurityException e =
        assertThrows(
            ExchangeSecurityException.class, () -> tradeService.placeLimitOrder(order("1", "0.5")));
    assertThat(e.getMessage()).contains("derives to").contains("configured address");
    assertThat(server.findAll(postRequestedFor(urlEqualTo("/order")))).isEmpty();
  }

  @Test
  void placeLimitOrder_missingSigningKey_throws() {
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(PolymarketExchange.PARAM_SIGNING_KEY, "");

    ExchangeSecurityException e =
        assertThrows(
            ExchangeSecurityException.class, () -> tradeService.placeLimitOrder(order("1", "0.5")));
    assertThat(e.getMessage()).contains("signing_key");
  }

  @Test
  void placeLimitOrder_malformedSigningKey_throws() {
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(PolymarketExchange.PARAM_SIGNING_KEY, "0xnothex");

    ExchangeSecurityException e =
        assertThrows(
            ExchangeSecurityException.class, () -> tradeService.placeLimitOrder(order("1", "0.5")));
    assertThat(e.getMessage()).containsIgnoringCase("parse");
  }

  @Test
  void placeLimitOrder_unresolvableInstrument_throws() {
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(
            PolymarketExchange.PARAM_TOKEN_IDS, new HashMap<String, String>());

    LimitOrder order =
        new LimitOrder.Builder(OrderType.BID, new CurrencyPair("FOO", "USDC"))
            .originalAmount(BigDecimal.ONE)
            .limitPrice(new BigDecimal("0.5"))
            .build();
    assertThrows(ExchangeException.class, () -> tradeService.placeLimitOrder(order));
  }

  @Test
  void placeLimitOrder_fallsBackToGammaResolutionWhenNotMapped() throws Exception {
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(
            PolymarketExchange.PARAM_TOKEN_IDS, new HashMap<String, String>());

    String dynamicToken = "999999999999999999999999999999999999999999999999999999999999";
    server.stubFor(
        get(com.github.tomakehurst.wiremock.client.WireMock.urlMatching(
                "/events/slug/btc-updown-5m-\\d+"))
            .willReturn(
                okJson(
                    "{\"slug\":\"btc-updown-5m-0\",\"markets\":[{\"question\":\"up?\","
                        + "\"clobTokenIds\":\"[\\\""
                        + dynamicToken
                        + "\\\",\\\"888\\\"]\"}]}")));
    server.stubFor(post(urlEqualTo("/order")).willReturn(okJson("{\"orderID\":\"x\"}")));

    tradeService.placeLimitOrder(order("1", "0.5"));

    assertThat(capturedOrder().path("tokenId").asText()).isEqualTo(dynamicToken);
    server.verify(
        1,
        getRequestedFor(
            com.github.tomakehurst.wiremock.client.WireMock.urlMatching("/events/slug/.*")));
  }

  @Test
  void cancelOrder_sendsDeleteWithBodyAndHmacHeaders() throws Exception {
    server.stubFor(
        delete(urlEqualTo("/order")).willReturn(okJson("{\"canceled\":[\"0xabc123\"]}")));

    assertThat(tradeService.cancelOrder("0xabc123")).isTrue();

    List<LoggedRequest> requests = server.findAll(deleteRequestedFor(urlEqualTo("/order")));
    assertThat(requests).hasSize(1);
    LoggedRequest request = requests.get(0);
    assertThat(request.getBodyAsString()).isEqualTo("{\"orderID\":\"0xabc123\"}");
    assertThat(request.getHeader("POLY_ADDRESS")).isEqualTo(ADDRESS);
    String expectedSignature =
        PolymarketDigest.createInstance(API_SECRET)
            .digest(
                request.getHeader("POLY_TIMESTAMP"), "DELETE", "/order", request.getBodyAsString());
    assertThat(request.getHeader("POLY_SIGNATURE")).isEqualTo(expectedSignature);
  }

  @Test
  void getOrder_adaptsStatusFillAndPrice() throws Exception {
    server.stubFor(
        get(urlEqualTo("/data/order/0xabc"))
            .willReturn(
                okJson(
                    "{\"id\":\"0xabc\",\"status\":\"MATCHED\",\"side\":\"BUY\",\"price\":\"0.55\","
                        + "\"original_size\":\"10\",\"size_matched\":\"10\",\"asset_id\":\""
                        + TOKEN_ID
                        + "\"}")));

    Collection<Order> orders = tradeService.getOrder("0xabc");
    assertThat(orders).hasSize(1);
    Order order = orders.iterator().next();
    assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.FILLED);
    assertThat(order.getId()).isEqualTo("0xabc");
    assertThat(order.getType()).isEqualTo(OrderType.BID);
    assertThat(order.getCumulativeAmount()).isEqualByComparingTo("10");
    assertThat(order.getAveragePrice()).isEqualByComparingTo("0.55");

    LoggedRequest request = server.findAll(getRequestedFor(urlEqualTo("/data/order/0xabc"))).get(0);
    String expectedSignature =
        PolymarketDigest.createInstance(API_SECRET)
            .digest(request.getHeader("POLY_TIMESTAMP"), "GET", "/data/order/0xabc", null);
    assertThat(request.getHeader("POLY_SIGNATURE")).isEqualTo(expectedSignature);
  }

  @Test
  void getOrder_liveMapsToOpen() throws Exception {
    server.stubFor(
        get(urlEqualTo("/data/order/0xdef"))
            .willReturn(
                okJson(
                    "{\"id\":\"0xdef\",\"status\":\"LIVE\",\"side\":\"SELL\",\"price\":\"0.42\","
                        + "\"original_size\":\"7\",\"size_matched\":\"0\"}")));

    Collection<Order> orders = tradeService.getOrder("0xdef");
    assertThat(orders.iterator().next().getStatus()).isEqualTo(Order.OrderStatus.OPEN);
  }

  @Test
  void getOrder_skipsIdsThatFail() throws Exception {
    server.stubFor(
        get(urlEqualTo("/data/order/0xbad"))
            .willReturn(aResponse().withStatus(500).withBody("{\"error\":\"boom\"}")));

    assertThat(tradeService.getOrder("0xbad")).isEmpty();
  }

  private static LimitOrder order(String amount, String price) {
    return new LimitOrder.Builder(OrderType.BID, INSTRUMENT)
        .originalAmount(new BigDecimal(amount))
        .limitPrice(new BigDecimal(price))
        .build();
  }

  private JsonNode capturedOrder() throws Exception {
    List<LoggedRequest> requests = server.findAll(postRequestedFor(urlEqualTo("/order")));
    assertThat(requests).hasSize(1);
    return mapper.readTree(requests.get(0).getBodyAsString()).path("order");
  }
}
