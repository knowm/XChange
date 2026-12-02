package info.bitrich.xchangestream.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import info.bitrich.xchangestream.gateio.dto.response.orderbook.GateioOrderBookV2Notification;
import info.bitrich.xchangestream.gateio.dto.response.orderbook.OrderBookV2Response;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;

class GateioStreamingAdaptersTest {

  private final ObjectMapper objectMapper = Config.getInstance().getObjectMapper();

  @Test
  void spot_obu_snapshot_orders_carry_the_currency_pair() throws Exception {
    GateioOrderBookV2Notification notification = readSpotOrderBook("spot.obu.snapshot.json");

    OrderBook orderBook = GateioStreamingAdapters.toOrderBookV2(notification);

    CurrencyPair expected = new CurrencyPair("SOL", "USDT");
    assertThat(orderBook.getBids()).hasSize(notification.getResult().getBids().size());
    LimitOrder bestBid = orderBook.getBids().get(0);
    LimitOrder bestAsk = orderBook.getAsks().get(0);
    assertThat(bestBid.getInstrument()).isEqualTo(expected);
    assertThat(bestAsk.getInstrument()).isEqualTo(expected);
  }

  @Test
  void spot_obu_response_resolves_no_instrument_for_a_malformed_stream_name() {
    OrderBookV2Response response = new OrderBookV2Response();
    response.setStreamName("ob.BTCUSDT.100");

    assertThat(response.getInstrument()).isNull();
  }

  private GateioOrderBookV2Notification readSpotOrderBook(String resourceName) throws IOException {
    GateioWsNotification notification =
        objectMapper.readValue(
            getClass().getClassLoader().getResourceAsStream(resourceName),
            GateioWsNotification.class);
    return (GateioOrderBookV2Notification) notification;
  }
}
