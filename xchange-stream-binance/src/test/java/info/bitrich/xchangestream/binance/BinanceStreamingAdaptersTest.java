package info.bitrich.xchangestream.binance;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.binance.dto.market.TradeBinanceWebsocketTransaction;
import java.io.InputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.marketdata.Trade;

class BinanceStreamingAdaptersTest {
  private static ObjectMapper mapper;

  @BeforeAll
  static void setupClass() {
    JsonFactory jf = new JsonFactory();
    jf.enable(JsonParser.Feature.ALLOW_COMMENTS);
    mapper = new ObjectMapper(jf);
  }

  private static Trade adapt(String resource) throws Exception {
    try (InputStream stream =
        BinanceStreamingAdaptersTest.class.getResourceAsStream("dto/" + resource)) {
      TradeBinanceWebsocketTransaction transaction =
          mapper.readValue(stream, TradeBinanceWebsocketTransaction.class);
      return BinanceStreamingAdapters.adaptRawTrade(
          transaction.getRawTrade(), new CurrencyPair("BNB", "BTC"));
    }
  }

  // Binance sends "m": true when the buyer was the maker, i.e. the taker (aggressor) sold. Public
  // trades are reported from the taker's side, so that must be an ASK.
  @Test
  void buyerMakerTradeIsAnAsk() throws Exception {
    Trade trade = adapt("testTradeEvent.json");

    assertThat(trade.getType()).isEqualTo(Order.OrderType.ASK);
    assertThat(trade.getId()).isEqualTo("12345");
    // order ids still follow the maker/taker flag: the buyer (88) was the maker
    assertThat(trade.getMakerOrderId()).isEqualTo("88");
    assertThat(trade.getTakerOrderId()).isEqualTo("50");
  }

  @Test
  void sellerMakerTradeIsABid() throws Exception {
    Trade trade = adapt("testTradeEventBuyerTaker.json");

    assertThat(trade.getType()).isEqualTo(Order.OrderType.BID);
    assertThat(trade.getId()).isEqualTo("12346");
    assertThat(trade.getMakerOrderId()).isEqualTo("50");
    assertThat(trade.getTakerOrderId()).isEqualTo("88");
  }
}
