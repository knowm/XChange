package org.knowm.xchange.bybit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.knowm.xchange.bybit.BybitResilience.POSITION_SET_LEVERAGE_LINEAR_RATE_LIMITER;

import com.github.tomakehurst.wiremock.matching.ContainsPattern;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.bybit.service.BaseWiremockTest;
import org.knowm.xchange.bybit.service.BybitAccountService;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.derivative.OptionsContract;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.instrument.Instrument;

class BybitExchangeTest extends BaseWiremockTest {

  @Test
  void symbolLoading() throws Exception {
    Exchange bybitExchange = createExchange();

    initGetStub(
        "/v5/market/instruments-info",
        "/getInstrumentSpot.json5",
        "category",
        new ContainsPattern("spot"));
    initGetStub(
        "/v5/market/instruments-info",
        "/getInstrumentLinear.json5",
        "category",
        new ContainsPattern("linear"));
    initGetStub(
        "/v5/market/instruments-info",
        "/getInstrumentInverse.json5",
        "category",
        new ContainsPattern("inverse"));
    initGetStub(
        "/v5/market/instruments-info",
        "/getInstrumentOption.json5",
        "category",
        new ContainsPattern("option"));
    initGetStub("/v5/account/fee-rate", "/getFeeRates.json5");

    ExchangeSpecification specification = bybitExchange.getExchangeSpecification();
    specification.setShouldLoadRemoteMetaData(true);
    bybitExchange.applySpecification(specification);

    Map<Instrument, InstrumentMetaData> instruments =
        bybitExchange.getExchangeMetaData().getInstruments();
    assertThat(instruments).hasSize(8);

    InstrumentMetaData tradingLinearPerp =
        instruments.get(new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP"));
    assertThat(tradingLinearPerp.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(tradingLinearPerp.getStatusRaw()).isEqualTo("Trading");
    assertThat(tradingLinearPerp.getOrderRestriction()).isNull();
    assertThat(tradingLinearPerp.getListingDate()).isEqualTo(Instant.ofEpochMilli(1585526400000L));
    assertThat(tradingLinearPerp.getExpirationDate()).isNull();
    assertThat(tradingLinearPerp.getDelistingDate()).isNull();
    assertThat(tradingLinearPerp.isTradable()).isTrue();

    InstrumentMetaData preLaunch =
        instruments.get(new FuturesContract(new CurrencyPair("ETH/USDT"), "PERP"));
    assertThat(preLaunch.getStatus()).isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(preLaunch.getStatusRaw()).isEqualTo("PreLaunch");
    assertThat(preLaunch.getListingDate()).isNull();
    assertThat(preLaunch.getDelistingDate()).isNull();
    assertThat(preLaunch.getExpirationDate()).isNull();

    InstrumentMetaData pendingOpen =
        instruments.get(new FuturesContract(new CurrencyPair("SOL/USDT"), "PERP"));
    assertThat(pendingOpen.getStatus()).isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(pendingOpen.getStatusRaw()).isEqualTo("PendingOpen");

    InstrumentMetaData closedFutures =
        instruments.get(new FuturesContract(new CurrencyPair("BTC/USDT"), "250428"));
    assertThat(closedFutures.getStatus()).isEqualTo(InstrumentStatus.EXPIRED);
    assertThat(closedFutures.getStatusRaw()).isEqualTo("Closed");
    assertThat(closedFutures.getListingDate()).isEqualTo(Instant.ofEpochMilli(1585526400000L));
    assertThat(closedFutures.getExpirationDate()).isEqualTo(Instant.ofEpochMilli(1745809200000L));
    assertThat(closedFutures.getDelistingDate()).isNull();
    assertThat(closedFutures.isTradable()).isFalse();

    InstrumentMetaData spot = instruments.get(new CurrencyPair("BTC/USDT"));
    assertThat(spot.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(spot.getStatusRaw()).isEqualTo("Trading");
    assertThat(spot.getListingDate()).isNull();
    assertThat(spot.getDelistingDate()).isNull();
    assertThat(spot.getExpirationDate()).isNull();

    InstrumentMetaData inversePerp =
        instruments.get(new FuturesContract(new CurrencyPair("BTC/USD"), "PERP"));
    assertThat(inversePerp.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(inversePerp.getListingDate()).isEqualTo(Instant.ofEpochMilli(1585526400000L));
    assertThat(inversePerp.getDelistingDate()).isNull();
    assertThat(inversePerp.getExpirationDate()).isNull();

    InstrumentMetaData option =
        instruments.entrySet().stream()
            .filter(entry -> entry.getKey() instanceof OptionsContract)
            .map(Map.Entry::getValue)
            .findFirst()
            .orElseThrow();
    assertThat(option.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(option.getStatusRaw()).isEqualTo("Trading");
    assertThat(option.getListingDate()).isEqualTo(Instant.ofEpochMilli(1672560000000L));
    assertThat(option.getExpirationDate()).isEqualTo(Instant.ofEpochMilli(1672732800000L));
    assertThat(option.getDelistingDate()).isNull();

    // A Closed LinearPerpetual was delisted, not expired: its deliveryTime is a delisting hint.
    InstrumentMetaData closedPerpetual =
        instruments.get(new FuturesContract(new CurrencyPair("XRP/USDT"), "PERP"));
    assertThat(closedPerpetual.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(closedPerpetual.getStatusRaw()).isEqualTo("Closed");
    assertThat(closedPerpetual.getListingDate()).isEqualTo(Instant.ofEpochMilli(1585526400000L));
    assertThat(closedPerpetual.getDelistingDate()).isEqualTo(Instant.ofEpochMilli(1745809200000L));
    assertThat(closedPerpetual.getExpirationDate()).isNull();
    assertThat(closedPerpetual.isTradable()).isFalse();
  }

  @Test
  void rateLimiterTest() throws Exception {
    Exchange bybitExchange = createExchange();
    bybitExchange
        .getResilienceRegistries()
        .rateLimiters()
        .replace(
            POSITION_SET_LEVERAGE_LINEAR_RATE_LIMITER,
            RateLimiter.of(
                POSITION_SET_LEVERAGE_LINEAR_RATE_LIMITER,
                RateLimiterConfig.custom()
                    .limitRefreshPeriod(Duration.ofSeconds(1))
                    .limitForPeriod(1)
                    .timeoutDuration(Duration.ofMillis(1))
                    .build()));
    initPostStub("/v5/position/set-leverage", "/setLeverage.json5");
    BybitAccountService bybitAccountService =
        (BybitAccountService) bybitExchange.getAccountService();
    boolean bybitSetLeverageBybitResult;
    Throwable exception = null;
    for (int i = 0; i <= 2; i++) {
      exception =
          catchThrowable(
              () -> bybitAccountService.setLeverage(new FuturesContract("ETH/USDT/PERP"), 1));
    }
    assertThat(exception).isInstanceOf(RequestNotPermitted.class);
  }
}
