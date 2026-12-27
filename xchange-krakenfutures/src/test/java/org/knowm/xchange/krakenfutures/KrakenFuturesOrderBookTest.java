package org.knowm.xchange.krakenfutures;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.krakenfutures.dto.marketData.KrakenFuturesOrderBook;

class KrakenFuturesOrderBookTest {

  private final ObjectMapper mapper =
      new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  @Test
  void bestPricesComeFirst() throws Exception {
    KrakenFuturesOrderBook answer =
        mapper.readValue(
            "{\"result\": \"success\", \"serverTime\": \"2026-12-26T14:05:42.245Z\","
                + " \"orderBook\": {"
                + "\"bids\": [[1, 340], [5, 1.12], [49427, 0.0853], [49428, 0.0463]],"
                + "\"asks\": [[49429, 0.0752], [49433, 0.1912], [9999999, 0.0001]]}}",
            KrakenFuturesOrderBook.class);
    answer.setInstrument(new FuturesContract("BTC/USD/PERP"));

    OrderBook book = KrakenFuturesAdapters.adaptOrderBook(answer);

    assertThat(book.getBids())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(
            new BigDecimal("49428"),
            new BigDecimal("49427"),
            new BigDecimal("5"),
            new BigDecimal("1"));
    assertThat(book.getBids().get(0).getOriginalAmount()).isEqualTo(new BigDecimal("0.0463"));
    assertThat(book.getAsks())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(
            new BigDecimal("49429"), new BigDecimal("49433"), new BigDecimal("9999999"));
  }
}
