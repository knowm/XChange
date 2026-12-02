package info.bitrich.xchangestream.gateio;

import static info.bitrich.xchangestream.core.StreamingExchange.*;
import static info.bitrich.xchangestream.service.netty.NettyStreamingService.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;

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

  private GateioWsNotification readNotification(String resourceName) throws IOException {
    return objectMapper.readValue(
        getClass().getClassLoader().getResourceAsStream(resourceName), GateioWsNotification.class);
  }
}
