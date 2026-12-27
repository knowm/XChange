package org.knowm.xchange.deribit.v2;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.deribit.v2.config.DeribitJacksonObjectMapperFactory;
import org.knowm.xchange.deribit.v2.dto.marketdata.DeribitTicker;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.marketdata.Ticker;

class DeribitAdaptersTest {

  @Test
  void adapt_ticker_uses_24h_stats_for_high_and_low() throws Exception {
    FuturesContract instrument = new FuturesContract(CurrencyPair.BTC_USD, "PERPETUAL");
    DeribitAdapters.putSymbolMapping("BTC-PERPETUAL", instrument);

    ObjectMapper mapper = new DeribitJacksonObjectMapperFactory().createObjectMapper();
    DeribitTicker deribitTicker =
        mapper.readValue(
            DeribitAdaptersTest.class.getResource(
                "/org/knowm/xchange/deribit/v2/dto/marketdata/example-ticker.json"),
            DeribitTicker.class);

    Ticker expected =
        new Ticker.Builder()
            .instrument(instrument)
            .last(new BigDecimal("49582.0"))
            .bid(new BigDecimal("49583.0"))
            .ask(new BigDecimal("49583.5"))
            .high(new BigDecimal("50440.0"))
            .low(new BigDecimal("48935.0"))
            .volume(new BigDecimal("61972.83366442"))
            .bidSize(new BigDecimal("77480.0"))
            .askSize(new BigDecimal("15890.0"))
            .timestamp(Date.from(Instant.ofEpochMilli(1798406881299L)))
            .build();

    assertThat(DeribitAdapters.adaptTicker(deribitTicker))
        .usingRecursiveComparison()
        .isEqualTo(expected);
  }
}
