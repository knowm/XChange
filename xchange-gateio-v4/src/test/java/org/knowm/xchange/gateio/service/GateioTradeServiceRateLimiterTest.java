package org.knowm.xchange.gateio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.gateio.GateioExchangeWiremock;
import org.knowm.xchange.gateio.GateioResilience;
import org.knowm.xchange.service.trade.params.DefaultCancelOrderByInstrumentAndIdParams;
import org.knowm.xchange.service.trade.params.orders.DefaultQueryOrderParamInstrument;

/**
 * Checks that the REST order endpoints are rate limited: once the quota of the limiter they are
 * decorated with is exhausted, the call is rejected locally with {@link RequestNotPermitted} and
 * never reaches the exchange.
 */
class GateioTradeServiceRateLimiterTest extends GateioExchangeWiremock {

  /**
   * The registries of the exchange itself are created once per JVM and shared with the other test
   * classes, so the quota is drained in a private copy instead.
   */
  private final ResilienceRegistries registries = GateioResilience.createRegistries(false);

  private GateioTradeService tradeService;

  @BeforeEach
  void enableRateLimiter() {
    exchange.getExchangeSpecification().getResilience().setRateLimiterEnabled(true);
    tradeService = new GateioTradeService(exchange, registries);
  }

  @AfterEach
  void disableRateLimiter() {
    exchange.getExchangeSpecification().getResilience().setRateLimiterEnabled(false);
  }

  @Test
  void cancel_order_is_limited_by_the_rest_cancel_limiter() {
    registries.rateLimiters().rateLimiter(GateioResilience.CANCEL_ORDER).drainPermissions();

    assertThatExceptionOfType(RequestNotPermitted.class)
        .isThrownBy(
            () ->
                tradeService.cancelOrder(
                    new DefaultCancelOrderByInstrumentAndIdParams(
                        CurrencyPair.BTC_USDT, "376835979523")));
  }

  @Test
  void get_order_is_limited_by_a_limiter_of_its_own() {
    registries.rateLimiters().rateLimiter(GateioResilience.GET_ORDER).drainPermissions();

    assertThatExceptionOfType(RequestNotPermitted.class)
        .isThrownBy(
            () ->
                tradeService.getOrder(
                    new DefaultQueryOrderParamInstrument(CurrencyPair.BTC_USDT, "342251629898")));
  }

  @Test
  void exhausting_the_cancel_quota_does_not_block_reading_orders() throws Exception {
    registries.rateLimiters().rateLimiter(GateioResilience.CANCEL_ORDER).drainPermissions();

    assertThat(
            tradeService
                .getOrder(
                    new DefaultQueryOrderParamInstrument(CurrencyPair.BTC_USDT, "342251629898"))
                .iterator()
                .next()
                .getId())
        .isEqualTo("342251629898");
  }
}
