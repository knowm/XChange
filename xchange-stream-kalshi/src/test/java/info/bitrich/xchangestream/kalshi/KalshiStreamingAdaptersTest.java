package info.bitrich.xchangestream.kalshi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.kalshi.dto.KalshiTickerMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiTradeMessage;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.kalshi.KalshiAdapters;

public class KalshiStreamingAdaptersTest {

  // An obviously fictitious market ticker used throughout these tests.
  private static final CurrencyPair INSTRUMENT =
      KalshiAdapters.adaptInstrument("KXEXAMPLE-99DEC31-T50");

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void adaptsTickerMessage() throws Exception {
    KalshiTickerMessage message =
        objectMapper.readValue(
            "{\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\", \"price_dollars\": \"0.4600\","
                + " \"yes_bid_dollars\": \"0.4500\", \"yes_ask_dollars\": \"0.4700\","
                + " \"volume_fp\": \"1234.00\", \"ts_ms\": 1700000000000}",
            KalshiTickerMessage.class);

    Ticker ticker = KalshiStreamingAdapters.adaptTicker(message, INSTRUMENT);

    assertThat(ticker.getInstrument()).isEqualTo(INSTRUMENT);
    assertThat(ticker.getLast()).isEqualByComparingTo(new BigDecimal("0.46"));
    assertThat(ticker.getBid()).isEqualByComparingTo(new BigDecimal("0.45"));
    assertThat(ticker.getAsk()).isEqualByComparingTo(new BigDecimal("0.47"));
    assertThat(ticker.getVolume()).isEqualByComparingTo(new BigDecimal("1234"));
    assertThat(ticker.getTimestamp().getTime()).isEqualTo(1700000000000L);
  }

  @Test
  void adaptsTradeMessage() throws Exception {
    KalshiTradeMessage message =
        objectMapper.readValue(
            "{\"trade_id\": \"t-1\", \"market_ticker\": \"KXEXAMPLE-99DEC31-T50\","
                + " \"yes_price_dollars\": \"0.4400\", \"no_price_dollars\": \"0.5600\","
                + " \"count_fp\": \"5.00\", \"taker_outcome_side\": \"yes\","
                + " \"taker_book_side\": \"bid\", \"ts_ms\": 1700000000000}",
            KalshiTradeMessage.class);

    Trade trade = KalshiStreamingAdapters.adaptTrade(message, INSTRUMENT);

    assertThat(trade.getId()).isEqualTo("t-1");
    assertThat(trade.getType()).isEqualTo(OrderType.BID);
    assertThat(trade.getPrice()).isEqualByComparingTo(new BigDecimal("0.44"));
    assertThat(trade.getOriginalAmount()).isEqualByComparingTo(new BigDecimal("5"));
    assertThat(trade.getTimestamp().getTime()).isEqualTo(1700000000000L);
  }
}
