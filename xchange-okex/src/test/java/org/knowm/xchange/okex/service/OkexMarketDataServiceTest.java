package org.knowm.xchange.okex.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.CandleStick;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.okex.OkexExchange;
import org.knowm.xchange.okex.OkexResilience;
import org.knowm.xchange.okex.dto.OkexResponse;
import org.knowm.xchange.okex.dto.marketdata.OkexCandleStick;
import org.knowm.xchange.service.marketdata.MarketDataService;
import org.knowm.xchange.service.trade.params.DefaultCandleStickParam;

class OkexMarketDataServiceTest {

  private static final Instant START = Instant.parse("2026-12-31T17:00:00Z");
  private static final Instant END = Instant.parse("2026-12-31T22:00:00Z");

  private final DefaultCandleStickParam params =
      new DefaultCandleStickParam(Date.from(START), Date.from(END), 3600);

  private MarketDataService marketDataService;

  @BeforeEach
  void setUp() throws Exception {
    OkexExchange exchange =
        ExchangeFactory.INSTANCE.createExchangeWithoutSpecification(OkexExchange.class);
    ExchangeSpecification specification = exchange.getDefaultExchangeSpecification();
    specification.setShouldLoadRemoteMetaData(false);
    exchange.applySpecification(specification);

    // BTC-USDT, 1H, candles opened from 16:00 to 22:00
    List<OkexCandleStick> recorded =
        new ObjectMapper()
            .readValue(
                getClass().getResourceAsStream("/getHistoryCandles.json5"),
                new TypeReference<OkexResponse<List<OkexCandleStick>>>() {})
            .getData();

    marketDataService =
        new OkexMarketDataService(exchange, OkexResilience.createRegistries()) {
          /** Like the exchange: both bounds are exclusive. */
          @Override
          public OkexResponse<List<OkexCandleStick>> getHistoryCandle(
              String instrument, String after, String before, String bar, String limit) {
            return new OkexResponse<>(
                null,
                "0",
                "",
                recorded.stream()
                    .filter(candle -> candle.getTimestamp() < Long.parseLong(after))
                    .filter(candle -> candle.getTimestamp() > Long.parseLong(before))
                    .collect(Collectors.toList()));
          }
        };
  }

  @Test
  void getCandleStickDataOfCurrencyPair() throws Exception {
    CandleStickData candles = marketDataService.getCandleStickData(CurrencyPair.BTC_USDT, params);

    assertThat(candles.getInstrument()).isEqualTo(CurrencyPair.BTC_USDT);
    assertThat(candles.getCandleSticks()).isNotEmpty();
  }

  @Test
  void getCandleStickDataFromStartDate() throws Exception {
    CandleStickData candles =
        marketDataService.getCandleStickData((Instrument) CurrencyPair.BTC_USDT, params);

    assertThat(candles.getCandleSticks())
        .extracting(CandleStick::getTimestamp)
        .containsExactly(
            START,
            Instant.parse("2026-12-31T18:00:00Z"),
            Instant.parse("2026-12-31T19:00:00Z"),
            Instant.parse("2026-12-31T20:00:00Z"),
            Instant.parse("2026-12-31T21:00:00Z"));
  }
}
