package info.bitrich.xchangestream.gateio;

import static info.bitrich.xchangestream.core.StreamingExchange.*;
import static info.bitrich.xchangestream.service.netty.NettyStreamingService.DEFAULT_IDLE_TIMEOUT;
import static info.bitrich.xchangestream.service.netty.NettyStreamingService.DEFAULT_RETRY_DURATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.observers.TestObserver;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.exceptions.ExchangeSecurityException;

class GateioUserTradeStreamingServiceTest {

  private ExchangeSpecification exchangeSpecification;

  static class TestableGateioUserTradeStreamingService extends GateioUserTradeStreamingService {
    public TestableGateioUserTradeStreamingService(
        String privateApiUrl,
        String apiSecret,
        ExchangeSpecification exchangeSpecification,
        boolean isFuturesEnabled) {
      super(privateApiUrl, apiSecret, exchangeSpecification, isFuturesEnabled);
    }

    @Override
    protected Completable openConnection() {
      return Completable.complete();
    }

    @Override
    public void sendMessage(String message) {
      // no-op for unit testing without netty socket
    }
  }

  @BeforeEach
  void setUp() {
    exchangeSpecification = new ExchangeSpecification(GateioStreamingExchange.class);
    exchangeSpecification.setApiKey("test-api-key");
    exchangeSpecification.setSecretKey("test-api-secret");
    exchangeSpecification.setExchangeSpecificParametersItem(
        WS_CONNECTION_TIMEOUT, Duration.ofMillis(200));
    exchangeSpecification.setExchangeSpecificParametersItem(
        WS_RETRY_DURATION, DEFAULT_RETRY_DURATION);
    exchangeSpecification.setExchangeSpecificParametersItem(WS_IDLE_TIMEOUT, DEFAULT_IDLE_TIMEOUT);
  }

  @Test
  void connect_completes_when_login_ack_arrives_spot() {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);

    TestObserver<Void> testObserver = service.connect().test();

    testObserver.assertNotComplete();
    assertThat(service.isLoginDone()).isFalse();

    service.messageHandler("{\"header\":{\"channel\":\"spot.login\",\"status\":\"200\"}}");

    testObserver.assertComplete();
    testObserver.assertNoErrors();
    assertThat(service.isLoginDone()).isTrue();
  }

  @Test
  void connect_completes_when_login_ack_arrives_futures() {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://fx-ws.gateio.ws/v4/ws/usdt", "test-api-secret", exchangeSpecification, true);

    TestObserver<Void> testObserver = service.connect().test();

    testObserver.assertNotComplete();
    assertThat(service.isLoginDone()).isFalse();

    service.messageHandler("{\"header\":{\"channel\":\"futures.login\",\"status\":\"200\"}}");

    testObserver.assertComplete();
    testObserver.assertNoErrors();
    assertThat(service.isLoginDone()).isTrue();
  }

  @Test
  void connect_errors_when_login_returns_non_200() {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);

    TestObserver<Void> testObserver = service.connect().test();

    testObserver.assertNotComplete();
    assertThat(service.isLoginDone()).isFalse();

    service.messageHandler(
        "{\"header\":{\"channel\":\"spot.login\",\"status\":\"401\"},"
            + "\"data\":{\"errs\":{\"label\":\"INVALID_KEY\",\"message\":\"Invalid API key\"}}}");

    testObserver.assertError(
        e ->
            e instanceof ExchangeSecurityException
                && e.getMessage()
                    .equals("Login failed: status 401 - INVALID_KEY - Invalid API key"));
    assertThat(service.isLoginDone()).isFalse();
  }

  @Test
  void connect_errors_on_timeout_if_ack_never_arrives() {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);

    TestObserver<Void> testObserver = service.connect().test();

    testObserver.awaitDone(1, TimeUnit.SECONDS);

    testObserver.assertError(TimeoutException.class);
    assertThat(service.isLoginDone()).isFalse();
  }

  @Test
  void connect_errors_when_api_key_missing() {
    exchangeSpecification.setApiKey(null);
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);

    TestObserver<Void> testObserver = service.connect().test();

    testObserver.assertError(
        e ->
            e instanceof ExchangeSecurityException
                && e.getMessage().equals("API key is not specified"));
    assertThat(service.isLoginDone()).isFalse();
  }

  @Test
  void disconnect_resets_login_done() {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);

    TestObserver<Void> testObserver = service.connect().test();
    service.messageHandler("{\"header\":{\"channel\":\"spot.login\",\"status\":\"200\"}}");
    testObserver.assertComplete();
    assertThat(service.isLoginDone()).isTrue();

    service.disconnect().test().assertComplete();
    assertThat(service.isLoginDone()).isFalse();
  }

  private static final ObjectMapper MAPPER = Config.getInstance().getObjectMapper();

  private String spotAmendMessage(LimitOrder order) throws IOException {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://api.gateio.ws/ws/v4/", "test-api-secret", exchangeSpecification, false);
    return service.getSubscribeMessage(Config.SPOT_ORDER_AMEND_CHANNEL, "req-4", order);
  }

  private static LimitOrder spotAmendOrder(
      String id, String userReference, BigDecimal price, BigDecimal amount) {
    return new LimitOrder.Builder(OrderType.BID, CurrencyPair.BTC_USDT)
        .id(id)
        .userReference(userReference)
        .limitPrice(price)
        .originalAmount(amount)
        .build();
  }

  @Test
  void spot_amend_message_builds_spot_order_amend_request() throws IOException {
    JsonNode request =
        MAPPER.readTree(
            spotAmendMessage(
                spotAmendOrder(
                    "1852454420", null, new BigDecimal("65000"), new BigDecimal("0.001"))));

    assertThat(request.path("channel").asText()).isEqualTo("spot.order_amend");
    assertThat(request.path("event").asText()).isEqualTo("api");
    assertThat(request.path("payload").path("req_id").asText()).isEqualTo("req-4");
    JsonNode reqParam = request.path("payload").path("req_param");
    assertThat(reqParam.path("order_id").asText()).isEqualTo("1852454420");
    assertThat(reqParam.path("currency_pair").asText()).isEqualTo("BTC_USDT");
    assertThat(reqParam.path("price").isTextual()).isTrue();
    assertThat(reqParam.path("price").asText()).isEqualTo("65000");
    assertThat(reqParam.path("amount").isTextual()).isTrue();
    assertThat(reqParam.path("amount").asText()).isEqualTo("0.001");
  }

  @Test
  void spot_amend_message_prefers_user_reference_over_order_id() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(
                    spotAmendOrder("1852454420", "t-abc123", new BigDecimal("65000"), null)))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.path("order_id").asText()).isEqualTo("t-abc123");
  }

  @Test
  void spot_amend_message_ignores_placeholder_user_reference() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(spotAmendOrder("1852454420", "-", new BigDecimal("65000"), null)))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.path("order_id").asText()).isEqualTo("1852454420");
  }

  @Test
  void spot_amend_message_falls_back_to_order_id_without_user_reference() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(spotAmendOrder("1852454420", "", new BigDecimal("65000"), null)))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.path("order_id").asText()).isEqualTo("1852454420");
  }

  @Test
  void spot_amend_message_writes_plain_decimal_strings() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(
                    spotAmendOrder(
                        "1852454420", null, new BigDecimal("1E+2"), new BigDecimal("1E+1"))))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.path("price").asText()).isEqualTo("100");
    assertThat(reqParam.path("amount").asText()).isEqualTo("10");
  }

  @Test
  void spot_amend_message_omits_absent_price_or_amount() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(spotAmendOrder("1852454420", null, null, new BigDecimal("0.001"))))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.has("price")).isFalse();
    assertThat(reqParam.path("amount").asText()).isEqualTo("0.001");
  }

  @Test
  void spot_amend_message_rejects_order_without_price_and_amount() {
    assertThatThrownBy(() -> spotAmendMessage(spotAmendOrder("1852454420", null, null, null)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void spot_amend_message_rejects_order_without_identifier() {
    assertThatThrownBy(
            () -> spotAmendMessage(spotAmendOrder(null, null, new BigDecimal("65000"), null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> spotAmendMessage(spotAmendOrder(null, "-", new BigDecimal("65000"), null)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void spot_amend_message_falls_back_to_order_id_for_non_text_user_reference() throws IOException {
    JsonNode reqParam =
        MAPPER
            .readTree(
                spotAmendMessage(
                    spotAmendOrder("1852454420", "abc123", new BigDecimal("65000"), null)))
            .path("payload")
            .path("req_param");

    assertThat(reqParam.path("order_id").asText()).isEqualTo("1852454420");
  }

  private String futuresAmendMessage(LimitOrder order) throws IOException {
    TestableGateioUserTradeStreamingService service =
        new TestableGateioUserTradeStreamingService(
            "wss://fx-ws.gateio.ws/v4/ws/usdt", "test-api-secret", exchangeSpecification, true);
    return service.getSubscribeMessage(
        Config.FUTURES_ORDER_AMEND_CHANNEL, "req-5", order, new BigDecimal("1"));
  }

  private static LimitOrder futuresAmendOrder(String id, String userReference) {
    return new LimitOrder.Builder(OrderType.BID, new FuturesContract("BTC/USDT/PERP"))
        .id(id)
        .userReference(userReference)
        .originalAmount(new BigDecimal("1"))
        .limitPrice(new BigDecimal("1686"))
        .build();
  }

  private JsonNode amendReqParam(String message) throws IOException {
    return MAPPER.readTree(message).path("payload").path("req_param");
  }

  @Test
  void futures_amend_message_prefers_text_user_reference_over_order_id() throws IOException {
    assertThat(
            amendReqParam(futuresAmendMessage(futuresAmendOrder("123456", "t-abc123")))
                .path("order_id")
                .asText())
        .isEqualTo("t-abc123");
  }

  @Test
  void futures_amend_message_ignores_placeholder_user_reference() throws IOException {
    assertThat(
            amendReqParam(futuresAmendMessage(futuresAmendOrder("123456", "-")))
                .path("order_id")
                .asText())
        .isEqualTo("123456");
  }

  @Test
  void futures_amend_message_falls_back_to_order_id_for_non_text_user_reference()
      throws IOException {
    assertThat(
            amendReqParam(futuresAmendMessage(futuresAmendOrder("123456", "abc123")))
                .path("order_id")
                .asText())
        .isEqualTo("123456");
  }

  @Test
  void futures_amend_message_rejects_order_without_identifier() {
    assertThatThrownBy(() -> futuresAmendMessage(futuresAmendOrder(null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> futuresAmendMessage(futuresAmendOrder("", "-")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
