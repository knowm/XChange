package info.bitrich.xchangestream.gateio;

import static info.bitrich.xchangestream.core.StreamingExchange.*;
import static info.bitrich.xchangestream.service.netty.NettyStreamingService.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import io.reactivex.rxjava3.core.Observable;
import java.io.IOException;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.instrument.Instrument;

class GateioStreamingServiceTest {
  static ExchangeSpecification exchangeSpecification =
      new ExchangeSpecification(GateioStreamingExchange.class);
  static GateioStreamingService gateioStreamingService;
  ObjectMapper objectMapper = Config.getInstance().getObjectMapper();

  @BeforeAll
  static void init() {
    exchangeSpecification.setExchangeSpecificParametersItem(
        WS_CONNECTION_TIMEOUT, DEFAULT_CONNECTION_TIMEOUT);
    exchangeSpecification.setExchangeSpecificParametersItem(
        WS_RETRY_DURATION, DEFAULT_RETRY_DURATION);
    exchangeSpecification.setExchangeSpecificParametersItem(WS_IDLE_TIMEOUT, DEFAULT_IDLE_TIMEOUT);
    gateioStreamingService =
        new GateioStreamingService("", null, null, exchangeSpecification, false);
  }

  @Test
  void channel_name_from_orderbook_update() throws Exception {
    GateioWsNotification notification = readNotification("spot.order_book.update.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.order_book-BTC/USDT");
  }

  @Test
  void channel_name_from_spot_obu_snapshot() throws Exception {
    GateioWsNotification notification = readNotification("spot.obu.snapshot.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.obu-SOL/USDT");
  }

  @Test
  void channel_name_from_spot_obu_update() throws Exception {
    GateioWsNotification notification = readNotification("spot.obu.update.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.obu-SOL/USDT");
  }

  @Test
  void subscribe_message_for_spot_obu_carries_the_requested_level() throws Exception {
    String message =
        gateioStreamingService.getSubscribeMessage(
            "spot.obu-SOL/USDT", new CurrencyPair("SOL", "USDT"), 400);
    assertThat(message).contains("\"channel\":\"spot.obu\"");
    assertThat(message).contains("\"payload\":[\"ob.SOL_USDT.400\"]");
  }

  @Test
  void subscribe_message_rejects_an_unsupported_spot_obu_level() {
    assertThatThrownBy(
            () ->
                gateioStreamingService.getSubscribeMessage(
                    "spot.obu-SOL/USDT", new CurrencyPair("SOL", "USDT"), 100))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void channel_name_from_ticker_update() throws Exception {
    GateioWsNotification notification = readNotification("spot.ticker.update.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.tickers-BTC/USDT");
  }

  @Test
  void channel_name_from_trade_update() throws Exception {
    GateioWsNotification notification = readNotification("spot.trades.update.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.trades-GT/USDT");
  }

  @Test
  void channel_name_from_subscribe_event() throws Exception {
    GateioWsNotification notification = readNotification("subscribe.event.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.order_book");
  }

  @Test
  void channel_name_from_unsubscribe_event() throws Exception {
    GateioWsNotification notification = readNotification("unsubscribe.event.json");
    String actual = gateioStreamingService.getChannelNameFromMessage(notification);
    assertThat(actual).isEqualTo("spot.trades");
  }

  @Test
  void channel_name_from_futures_positions_update() throws Exception {
    GateioWsNotification multipleNotification = readNotification("futures.positions.update.json");
    var single =
        ((info.bitrich.xchangestream.gateio.dto.response.position
                    .GateioMultipleFuturesPositionNotification)
                multipleNotification)
            .toSingleNotifications()
            .get(0);

    String actual = gateioStreamingService.getChannelNameFromMessage(single);

    assertThat(actual).isEqualTo("futures.positions-ETH/USDT/PERP");
  }

  @Test
  void subscribe_message_for_futures_positions_carries_the_contract() throws Exception {
    GateioStreamingService service =
        new GateioStreamingService("", "key", "secret", exchangeSpecification, true);

    String message =
        service.getSubscribeMessage(
            "futures.positions-ETH/USDT/PERP",
            new org.knowm.xchange.derivative.FuturesContract("ETH/USDT/PERP"));

    assertThat(message).contains("\"channel\":\"futures.positions\"");
    assertThat(message).contains("\"payload\":[\"20011\",\"ETH_USDT\"]");
    assertThat(message).contains("\"auth\"");
  }

  @Test
  void subscribe_message_for_all_futures_positions_uses_bang_all() throws Exception {
    GateioStreamingService service =
        new GateioStreamingService("", "key", "secret", exchangeSpecification, true);

    String message = service.getSubscribeMessage("futures.positions", (Object) null);

    assertThat(message).contains("\"payload\":[\"20011\",\"!all\"]");
  }

  @Test
  void subscribe_failure_is_reported_to_the_subscription() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"spot.obu\",\"event\":\"subscribe\","
            + "\"payload\":[\"ob.SOL_USDT.100\"],"
            + "\"error\":{\"code\":2,\"message\":\"unsupported order book level: 100\"},"
            + "\"result\":{\"status\":\"fail\"}}");

    assertThat(service.errors).hasSize(1);
    assertThat(service.errors.get(0).getKey()).isEqualTo("spot.obu-SOL/USDT");
    assertThat(service.errors.get(0).getValue())
        .hasMessageContaining("unsupported order book level: 100");
  }

  @Test
  void unsubscribe_failure_is_not_reported_as_an_error() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"spot.obu\",\"event\":\"unsubscribe\","
            + "\"payload\":[\"ob.SOL_USDT.100\"],"
            + "\"error\":{\"code\":2,\"message\":\"not subscribed\"},"
            + "\"result\":{\"status\":\"fail\"}}");

    assertThat(service.errors).isEmpty();
  }

  @Test
  void unsubscribe_ack_without_an_instrument_does_not_break_the_message_handler() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"spot.orders\",\"event\":\"unsubscribe\","
            + "\"payload\":[\"!all\"],\"error\":{\"code\":4,\"message\":\"not subscribed\"}}");

    assertThat(service.errors).isEmpty();
  }

  @Test
  void successful_subscribe_ack_is_not_reported_as_an_error() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"spot.obu\",\"event\":\"subscribe\","
            + "\"payload\":[\"ob.SOL_USDT.400\"],\"error\":null,"
            + "\"result\":{\"status\":\"success\"}}");

    assertThat(service.errors).isEmpty();
  }

  @Test
  void subscribe_ack_without_an_instrument_does_not_break_the_message_handler() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"spot.orders\",\"event\":\"subscribe\","
            + "\"payload\":[\"!all\"],\"error\":{\"code\":4,\"message\":\"Authentication fail\"}}");

    assertThat(service.errors).isEmpty();
  }

  @Test
  void subscribe_failure_from_a_futures_channel_is_only_logged() throws Exception {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"futures.obu\",\"event\":\"subscribe\","
            + "\"payload\":[\"ob.BTC_USDT.100\"],"
            + "\"error\":{\"code\":2,\"message\":\"unsupported order book level: 100\"}}");

    assertThat(service.errors).isEmpty();
  }

  @Test
  void a_failed_subscription_is_not_reused_for_the_next_request() throws Exception {
    Instrument instrumentSol = new CurrencyPair("SOL", "USDT");
    Observable<GateioWsNotification> first =
        gateioStreamingService.subscribeChannel("spot.obu", instrumentSol, 50);
    first.test().await(1, TimeUnit.SECONDS);

    Observable<GateioWsNotification> second =
        gateioStreamingService.subscribeChannel("spot.obu", instrumentSol, 400);

    assertThat(second).isNotSameAs(first);
  }

  @Test
  void futures_positions_update_reaches_broadcast_and_specific_subscriptions() throws Exception {
    RecordingSocketService service = new RecordingSocketService();

    var allPositions = service.subscribeChannel("futures.positions", (Instrument) null).test();
    var ethPositions =
        service
            .subscribeChannel(
                "futures.positions",
                new org.knowm.xchange.derivative.FuturesContract("ETH/USDT/PERP"))
            .test();
    var btcPositions =
        service
            .subscribeChannel(
                "futures.positions",
                new org.knowm.xchange.derivative.FuturesContract("BTC/USDT/PERP"))
            .test();

    service.messageHandler(readResource("futures.positions.update.json"));

    assertThat(allPositions.awaitCount(2).values()).hasSize(2);
    assertThat(ethPositions.awaitCount(2).values()).hasSize(2);
    assertThat(btcPositions.values()).isEmpty();
  }

  @Test
  void futures_positions_subscribe_rejection_is_reported_to_the_contract_subscription() {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"futures.positions\",\"event\":\"subscribe\","
            + "\"payload\":[\"20011\",\"ETH_USDT\"],"
            + "\"error\":{\"code\":2,\"message\":\"unknown contract\"}}");

    assertThat(service.errors).hasSize(1);
    assertThat(service.errors.get(0).getKey()).isEqualTo("futures.positions-ETH/USDT/PERP");
  }

  @Test
  void futures_positions_subscribe_rejection_is_reported_to_the_broadcast_subscription() {
    RecordingService service = new RecordingService(exchangeSpecification);

    service.messageHandler(
        "{\"time\":1796250699,\"channel\":\"futures.positions\",\"event\":\"subscribe\","
            + "\"payload\":[\"20011\",\"!all\"],"
            + "\"error\":{\"code\":4,\"message\":\"Authentication fail\"}}");

    assertThat(service.errors).hasSize(1);
    assertThat(service.errors.get(0).getKey()).isEqualTo("futures.positions");
  }

  private static class RecordingSocketService extends GateioStreamingService {
    RecordingSocketService() {
      super("", "key", "secret", exchangeSpecification, true);
    }

    @Override
    public boolean isSocketOpen() {
      return true;
    }
  }

  private static class RecordingService extends GateioStreamingService {

    private final List<Map.Entry<String, Throwable>> errors = new ArrayList<>();

    RecordingService(ExchangeSpecification exchangeSpecification) {
      super("", null, null, exchangeSpecification, false);
    }

    @Override
    protected void handleChannelError(String channel, Throwable t) {
      errors.add(new AbstractMap.SimpleEntry<>(channel, t));
    }
  }

  private String readResource(String resourceName) throws IOException {
    try (var is = getClass().getClassLoader().getResourceAsStream(resourceName)) {
      return new String(is.readAllBytes());
    }
  }

  private GateioWsNotification readNotification(String resourceName) throws IOException {
    return objectMapper.readValue(
        getClass().getClassLoader().getResourceAsStream(resourceName), GateioWsNotification.class);
  }
}
