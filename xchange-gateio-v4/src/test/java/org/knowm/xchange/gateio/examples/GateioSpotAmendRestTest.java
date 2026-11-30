package org.knowm.xchange.gateio.examples;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.gateio.GateioAdapters;
import org.knowm.xchange.gateio.GateioExchange;
import org.knowm.xchange.gateio.service.GateioTradeService;
import org.knowm.xchange.service.trade.params.orders.DefaultQueryOrderParamInstrument;
import org.knowm.xchange.utils.AuthUtils;
import org.knowm.xchange.utils.DigestUtils;

/**
 * Live checks for amending a Gate.io spot order over REST. Run them manually, they place real
 * orders (and cancel them again).
 *
 * <p>The point of these checks: Gate.io amends spot orders with PATCH, and the rescu transport of
 * this library cannot send PATCH (its default {@code java.net.HttpURLConnection} rejects that
 * method), so {@code GateioTradeService.changeOrder} refuses a spot instrument up front. The raw
 * checks below send the same PATCH with the JDK HTTP client, which is what a fixed transport would
 * send, and print how Gate.io answers the very same body.
 *
 * <pre>{@code
 * mvn -pl xchange-gateio-v4 -Denforcer.skip=true test \
 *     -Dtest=GateioSpotAmendRestTest -Dgateio.live=1
 * }</pre>
 *
 * <p>Credentials are read the usual way ({@link AuthUtils}, account {@code gateio-main}), the same
 * account as the other examples. The class is skipped without {@code -Dgateio.live=1}.
 */
@Slf4j
@EnabledIfSystemProperty(named = "gateio.live", matches = ".+")
class GateioSpotAmendRestTest {

  private static final CurrencyPair CURRENCY_PAIR = CurrencyPair.ETH_USDT;
  // Gate.io spot requires at least 3 USDT per order, so keep the amount above that even at the
  // far-from-market price used below (about half of the daily low)
  private static final BigDecimal AMOUNT = new BigDecimal("0.01");

  private final HttpClient httpClient = HttpClient.newHttpClient();

  private Exchange exchange;
  private String apiKey;
  private String secretKey;
  private String baseUrl;

  @BeforeEach
  void init() {
    ExchangeSpecification specification = new ExchangeSpecification(GateioExchange.class);
    AuthUtils.setApiAndSecretKey(specification, "gateio-main");
    exchange = ExchangeFactory.INSTANCE.createExchange(specification);
    apiKey = specification.getApiKey();
    secretKey = specification.getSecretKey();
    baseUrl = specification.getSslUri();
  }

  /** Confirms the library refuses a spot REST amend instead of failing in the HTTP transport. */
  @Test
  void spot_amend_through_the_library_is_refused() throws Exception {
    String userReference = "t-" + System.currentTimeMillis();
    String orderId = placeOrderFarFromMarket(userReference);
    try {
      LimitOrder amend =
          new LimitOrder.Builder(Order.OrderType.BID, CURRENCY_PAIR)
              .id(orderId)
              .userReference(userReference)
              .originalAmount(AMOUNT)
              .limitPrice(priceFarFromMarket().multiply(new BigDecimal("1.05")))
              .build();
      assertThatExceptionOfType(UnsupportedOperationException.class)
          .isThrownBy(() -> exchange.getTradeService().changeOrder(amend));
      log.info("the library refused the spot REST amend; order: {}", describe(orderId));
    } finally {
      cancelQuietly(orderId);
    }
  }

  /**
   * Same PATCH with a transport that supports it. First with string values, the way the Gate.io
   * documentation writes them, then with JSON numbers, the way {@code
   * GateioTradeService.changeOrder} builds its body today.
   */
  @Test
  void amend_spot_order_with_raw_patch_request() throws Exception {
    String orderId = placeOrderFarFromMarket("t-" + System.currentTimeMillis());
    try {
      BigDecimal stringPrice = priceFarFromMarket().multiply(new BigDecimal("1.05"));
      log.info(
          "PATCH with string values -> {}",
          patch(orderId, "{\"price\":\"" + stringPrice.toPlainString() + "\"}"));
      log.info("order after the string PATCH: {}", describe(orderId));

      BigDecimal numberPrice = stringPrice.multiply(new BigDecimal("1.05"));
      log.info(
          "PATCH with JSON numbers -> {}",
          patch(orderId, "{\"price\":" + numberPrice.toPlainString() + "}"));
      log.info("order after the number PATCH: {}", describe(orderId));
    } finally {
      cancelQuietly(orderId);
    }
  }

  /**
   * Checks whether Gate.io resolves the user reference ({@code text}) in the {@code order_id} path
   * segment, which is what the amend code prefers when a reference is present.
   */
  @Test
  void amend_spot_order_by_user_reference_text() throws Exception {
    String userReference = "t-" + System.currentTimeMillis();
    String orderId = placeOrderFarFromMarket(userReference);
    try {
      BigDecimal price = priceFarFromMarket().multiply(new BigDecimal("1.05"));
      log.info(
          "PATCH by text {} -> {}",
          userReference,
          patch(userReference, "{\"price\":\"" + price.toPlainString() + "\"}"));
      log.info("order {} after the PATCH by text: {}", orderId, describe(orderId));
    } finally {
      cancelQuietly(orderId);
    }
  }

  private BigDecimal priceFarFromMarket() throws IOException {
    Ticker ticker = exchange.getMarketDataService().getTicker(CURRENCY_PAIR);
    return ticker.getLow().multiply(new BigDecimal("0.5"));
  }

  private String placeOrderFarFromMarket(String userReference) throws IOException {
    LimitOrder order =
        new LimitOrder.Builder(Order.OrderType.BID, CURRENCY_PAIR)
            .originalAmount(AMOUNT)
            .limitPrice(priceFarFromMarket())
            .userReference(userReference)
            .build();
    String orderId = exchange.getTradeService().placeLimitOrder(order);
    log.info(
        "placed {} {} amount {} price {} id {} text {}",
        Order.OrderType.BID,
        CURRENCY_PAIR,
        AMOUNT,
        order.getLimitPrice(),
        orderId,
        userReference);
    return orderId;
  }

  private String describe(String orderId) {
    try {
      Order order =
          exchange
              .getTradeService()
              .getOrder(new DefaultQueryOrderParamInstrument(CURRENCY_PAIR, orderId))
              .iterator()
              .next();
      String price =
          order instanceof LimitOrder limitOrder ? " price=" + limitOrder.getLimitPrice() : "";
      return order.getStatus()
          + price
          + " original="
          + order.getOriginalAmount()
          + " remaining="
          + order.getRemainingAmount()
          + " filled="
          + order.getCumulativeAmount()
          + " text="
          + order.getUserReference();
    } catch (Exception e) {
      return "not readable: " + e;
    }
  }

  private void cancelQuietly(String orderId) {
    try {
      Order canceled =
          ((GateioTradeService) exchange.getTradeService()).cancelOrder(orderId, CURRENCY_PAIR);
      log.info("cancel {} -> {}", orderId, canceled.getStatus());
    } catch (Exception e) {
      log.warn("cancel {} failed", orderId, e);
    }
  }

  private String patch(String orderIdOrText, String jsonBody) throws Exception {
    URI uri =
        URI.create(
            baseUrl
                + "/api/v4/spot/orders/"
                + orderIdOrText
                + "?currency_pair="
                + GateioAdapters.toGateioInstrument(CURRENCY_PAIR));
    String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
    HttpRequest request =
        HttpRequest.newBuilder(uri)
            .header("KEY", apiKey)
            .header("Timestamp", timestamp)
            .header("SIGN", sign("PATCH", uri.getRawPath(), uri.getRawQuery(), jsonBody, timestamp))
            .header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(jsonBody))
            .build();
    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    return "HTTP " + response.statusCode() + " " + response.body();
  }

  /** Mirrors {@code GateioV4Digest}: HMAC-SHA512 over method, path, query, body hash, timestamp. */
  private String sign(String method, String path, String query, String body, String timestamp)
      throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-512");
    String hashedBody = DigestUtils.bytesToHex(md.digest(body.getBytes(StandardCharsets.UTF_8)));
    String payloadToSign =
        String.format(
            "%s\n%s\n%s\n%s\n%s", method, path, query == null ? "" : query, hashedBody, timestamp);
    Mac mac = Mac.getInstance("HmacSHA512");
    mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
    return DigestUtils.bytesToHex(mac.doFinal(payloadToSign.getBytes(StandardCharsets.UTF_8)));
  }
}
