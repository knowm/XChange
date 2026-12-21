package org.knowm.xchange.gateio;

import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import org.knowm.xchange.client.ResilienceRegistries;

public class GateioResilience {
  public static final String DYNAMIC_TRADING_FEE_RATE_LIMITER = "dynamicTradingFee";
  public static final String LEVERAGE_RATE_LIMITER = "setLeverage";
  public static final String POSITION_MODE_RATE_LIMITER = "setPositionMode";
  public static final String TICKERS_RATE_LIMITER = "tickers";
  public static final String FUNDING_HISTORY_RATE_LIMITER = "fundingHistory";
  public static final String CANDLESTICK_DATA_RATE_LIMITER = "candlestickData";

  /** REST order placement and amendment: Gate.io gives them a single shared quota. */
  public static final String PLACE_ORDER = "placeOrder";

  /**
   * WebSocket order placement and amendment: the exchange counts WebSocket traffic separately from
   * the REST one, so it gets its own limiter.
   */
  public static final String WS_PLACE_ORDER = "wsPlaceOrder";

  /** REST order cancellation. */
  public static final String CANCEL_ORDER = "cancelOrder";

  /** WebSocket cancellation of spot orders, a separate quota from the REST one. */
  public static final String WS_CANCEL_ORDER = "wsCancelOrder";

  /**
   * WebSocket cancellation of futures orders: the exchange allows noticeably more requests here
   * than for spot cancellations (measured ~400 r/s), hence a limiter of its own.
   */
  public static final String WS_FUTURES_CANCEL_ORDER = "wsFuturesCancelOrder";

  /** {@code GET /spot/orders/{id}} — covered by the "others: 200r/10s per endpoint" rule. */
  public static final String GET_ORDER = "getOrder";

  /** {@code GET /futures/{settle}/orders/{id}} — "others: 200r/10s per endpoint". */
  public static final String GET_FUTURES_ORDER = "getFuturesOrder";

  /** {@code GET /futures/{settle}/positions} — "others: 200r/10s per endpoint". */
  public static final String GET_POSITIONS = "getPositions";

  public static ResilienceRegistries createRegistries(boolean isFutures) {
    ResilienceRegistries registries = new ResilienceRegistries();
    registries
        .rateLimiters()
        .rateLimiter(
            DYNAMIC_TRADING_FEE_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .limitForPeriod(200)
                .timeoutDuration(Duration.ofSeconds(0))
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            LEVERAGE_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .timeoutDuration(Duration.ofSeconds(0))
                .limitForPeriod(200)
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            POSITION_MODE_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .timeoutDuration(Duration.ofSeconds(0))
                .limitForPeriod(200)
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            FUNDING_HISTORY_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .limitForPeriod(200)
                .timeoutDuration(Duration.ofSeconds(0))
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            CANDLESTICK_DATA_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .timeoutDuration(Duration.ofSeconds(0))
                .limitForPeriod(200)
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            TICKERS_RATE_LIMITER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(10))
                .timeoutDuration(Duration.ofSeconds(0))
                .limitForPeriod(200)
                .build());
    registries
        .rateLimiters()
        .rateLimiter(
            CANCEL_ORDER,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(1))
                .timeoutDuration(Duration.ofSeconds(0))
                .limitForPeriod(200)
                .build());
    // WebSocket cancellations are counted separately from the REST ones, and the exchange allows
    // noticeably more futures cancellations than spot ones.
    addRateLimiter(registries, WS_CANCEL_ORDER, 200, 1);
    addRateLimiter(registries, WS_FUTURES_CANCEL_ORDER, 400, 1);
    // Order details fall under the "others: 200r/10s per endpoint" rule, which is applied per
    // endpoint, so every endpoint gets its own limiter.
    addRateLimiter(registries, GET_ORDER, 200, 10);
    addRateLimiter(registries, GET_FUTURES_ORDER, 200, 10);
    addRateLimiter(registries, GET_POSITIONS, 200, 10);
    if (isFutures) {
      registries
          .rateLimiters()
          .rateLimiter(
              PLACE_ORDER,
              RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                  .limitRefreshPeriod(Duration.ofSeconds(1))
                  .timeoutDuration(Duration.ofSeconds(0))
                  .limitForPeriod(100)
                  .build());
      addRateLimiter(registries, WS_PLACE_ORDER, 100, 1);
    } else {
      registries
          .rateLimiters()
          .rateLimiter(
              PLACE_ORDER,
              RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                  .limitRefreshPeriod(Duration.ofSeconds(1))
                  .timeoutDuration(Duration.ofSeconds(0))
                  .limitForPeriod(10)
                  .build());
      addRateLimiter(registries, WS_PLACE_ORDER, 10, 1);
    }
    return registries;
  }

  private static void addRateLimiter(
      ResilienceRegistries registries, String name, int limitForPeriod, int refreshPeriodSeconds) {
    registries
        .rateLimiters()
        .rateLimiter(
            name,
            RateLimiterConfig.from(registries.rateLimiters().getDefaultConfig())
                .limitRefreshPeriod(Duration.ofSeconds(refreshPeriodSeconds))
                .limitForPeriod(limitForPeriod)
                .timeoutDuration(Duration.ofSeconds(0))
                .build());
  }
}
