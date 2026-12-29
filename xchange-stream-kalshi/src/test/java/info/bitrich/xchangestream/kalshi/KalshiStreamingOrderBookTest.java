package info.bitrich.xchangestream.kalshi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookDeltaMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookSnapshotMessage;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.kalshi.KalshiAdapters;

public class KalshiStreamingOrderBookTest {

  // An obviously fictitious market ticker used throughout these tests.
  private static final CurrencyPair INSTRUMENT =
      KalshiAdapters.adaptInstrument("KXEXAMPLE-99DEC31-T50");

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void buildsOrderBookFromSnapshotAndDeltas() throws Exception {
    KalshiStreamingOrderBook orderBook = new KalshiStreamingOrderBook(INSTRUMENT);

    orderBook.applySnapshot(
        objectMapper.readValue(
            "{\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\","
                + " \"yes_dollars_fp\": [[\"0.1000\", \"100.00\"], [\"0.1500\", \"50.00\"]],"
                + " \"no_dollars_fp\": [[\"0.3000\", \"30.00\"]]}",
            KalshiOrderbookSnapshotMessage.class));

    OrderBook book = orderBook.toOrderBook();
    assertThat(book.getBids())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(new BigDecimal("0.1500"), new BigDecimal("0.1000"));
    assertThat(book.getAsks())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(new BigDecimal("0.7000"));

    // Add 25 contracts to the YES bid at 0.15.
    orderBook.applyDelta(
        objectMapper.readValue(
            "{\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\", \"price_dollars\": \"0.1500\","
                + " \"delta_fp\": \"25.00\", \"side\": \"yes\", \"ts_ms\": 1700000000000}",
            KalshiOrderbookDeltaMessage.class));
    book = orderBook.toOrderBook();
    assertThat(book.getBids().get(0).getOriginalAmount())
        .isEqualByComparingTo(new BigDecimal("75"));

    // Remove the NO bid at 0.30 entirely, emptying the ask side.
    orderBook.applyDelta(
        objectMapper.readValue(
            "{\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\", \"price_dollars\": \"0.3000\","
                + " \"delta_fp\": \"-30.00\", \"side\": \"no\", \"ts_ms\": 1700000001000}",
            KalshiOrderbookDeltaMessage.class));
    book = orderBook.toOrderBook();
    assertThat(book.getAsks()).isEmpty();
    assertThat(book.getTimeStamp().getTime()).isEqualTo(1700000001000L);
  }

  @Test
  void ignoresDeltasBeforeTheInitialSnapshot() {
    KalshiStreamingOrderBook orderBook = new KalshiStreamingOrderBook(INSTRUMENT);

    orderBook.applyDelta(
        KalshiOrderbookDeltaMessage.builder()
            .marketTicker("KXEXAMPLE-99DEC31-T50")
            .price(new BigDecimal("0.15"))
            .delta(new BigDecimal("25.00"))
            .side("yes")
            .build());

    assertThat(orderBook.isInitialized()).isFalse();
    assertThat(orderBook.toOrderBook().getBids()).isEmpty();
  }

  @Test
  void treatsOmittedSnapshotSidesAsEmpty() throws Exception {
    KalshiStreamingOrderBook orderBook = new KalshiStreamingOrderBook(INSTRUMENT);

    orderBook.applySnapshot(
        objectMapper.readValue(
            "{\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\"}",
            KalshiOrderbookSnapshotMessage.class));

    assertThat(orderBook.isInitialized()).isTrue();
    assertThat(orderBook.toOrderBook().getBids()).isEmpty();
    assertThat(orderBook.toOrderBook().getAsks()).isEmpty();
  }
}
