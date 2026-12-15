package org.knowm.xchange.dto.marketdata;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.utils.ObjectMapperHelper;

class TickerTest {

  @Test
  void serializeDeserialize() throws Exception {
    Ticker ticker =
        new Ticker.Builder()
            .ask(new BigDecimal("0.12"))
            .askSize(new BigDecimal("0.13"))
            .bid(new BigDecimal("0.14"))
            .bidSize(new BigDecimal("0.14"))
            .currencyPair(CurrencyPair.ADA_BNB)
            .high(new BigDecimal("0.15"))
            .last(new BigDecimal("0.16"))
            .low(new BigDecimal("0.17"))
            .open(new BigDecimal("0.18"))
            .quoteVolume(new BigDecimal("0.19"))
            .timestamp(new Date())
            .volume(new BigDecimal("100000"))
            .vwap(new BigDecimal("0.2"))
            .percentageChange(new BigDecimal("4.2"))
            .build();
    Ticker copy = ObjectMapperHelper.viaJSON(ticker);
    assertThat(copy).isEqualToComparingFieldByField(ticker);
  }

  @Test
  void volumeIsNullWhenLastIsZeroWithNonZeroScale() {
    Ticker ticker =
        new Ticker.Builder()
            .instrument(CurrencyPair.BTC_USD)
            .quoteVolume(new BigDecimal("10"))
            .last(new BigDecimal("0.00000000"))
            .build();

    assertThat(ticker.getVolume()).isNull();
  }
}
