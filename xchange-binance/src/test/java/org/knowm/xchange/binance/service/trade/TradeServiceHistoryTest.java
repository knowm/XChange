package org.knowm.xchange.binance.service.trade;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Duration;
import java.util.Date;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.knowm.xchange.binance.AbstractResilienceTest;
import org.knowm.xchange.binance.BinanceAdapters;
import org.knowm.xchange.binance.dto.trade.BinanceTradeHistoryParams;
import org.knowm.xchange.binance.service.BinanceTradeService;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.service.trade.TradeService;
import org.slf4j.LoggerFactory;

class TradeServiceHistoryTest extends AbstractResilienceTest {

  private static final String MY_TRADES = "/api/v3/myTrades";

  static Stream<Arguments> spotWindows() {
    long start = 1_700_000_000_000L;
    long day = Duration.ofDays(1).toMillis();
    return Stream.of(
        Arguments.of(start, start + 2 * day, start + day),
        Arguments.of(start, start + day + 1, start + day),
        Arguments.of(start, start + day, start + day),
        Arguments.of(start, start + day / 2, start + day / 2),
        Arguments.of(start, null, null),
        Arguments.of(null, start + day, start + day),
        Arguments.of(null, null, null));
  }

  @ParameterizedTest
  @MethodSource("spotWindows")
  void requestsAtMostOneDayOfSpotTrades(Long start, Long end, Long expectedEnd) throws Exception {
    BinanceAdapters.putSymbolMapping("LTCBTC", CurrencyPair.LTC_BTC);
    TradeService service = createExchangeWithRetryDisabled().getTradeService();
    stubFor(
        get(urlPathEqualTo(MY_TRADES))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    BinanceTradeHistoryParams params = new BinanceTradeHistoryParams(CurrencyPair.LTC_BTC);
    params.setStartTime(start == null ? null : new Date(start));
    params.setEndTime(end == null ? null : new Date(end));

    Logger logger = (Logger) LoggerFactory.getLogger(BinanceTradeService.class);
    ListAppender<ILoggingEvent> logs = new ListAppender<>();
    logs.start();
    logger.addAppender(logs);
    try {
      service.getTradeHistory(params);
    } finally {
      logger.detachAppender(logs);
    }

    boolean clamped = end != null && !end.equals(expectedEnd);
    assertThat(logs.list.stream().filter(event -> event.getLevel() == Level.WARN))
        .hasSize(clamped ? 1 : 0);
    verify(1, getRequestedFor(urlPathEqualTo(MY_TRADES)));
    verify(
        getRequestedFor(urlPathEqualTo(MY_TRADES))
            .withQueryParam("startTime", start == null ? absent() : equalTo(start.toString()))
            .withQueryParam(
                "endTime", expectedEnd == null ? absent() : equalTo(expectedEnd.toString())));
    assertThat(params.getEndTime()).isEqualTo(end == null ? null : new Date(end));
  }
}
