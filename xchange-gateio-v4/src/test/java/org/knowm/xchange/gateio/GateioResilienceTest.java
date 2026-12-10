package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.resilience4j.ratelimiter.RateLimiter;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.client.ResilienceRegistries;

/**
 * Checks that the order-related rate limiters match the quotas published by Gate.io and that REST
 * and WebSocket traffic never shares a quota.
 */
class GateioResilienceTest {

  private static final String[] ORDER_LIMITERS = {
    GateioResilience.PLACE_ORDER,
    GateioResilience.WS_PLACE_ORDER,
    GateioResilience.CANCEL_ORDER,
    GateioResilience.WS_CANCEL_ORDER,
    GateioResilience.WS_FUTURES_CANCEL_ORDER,
    GateioResilience.GET_ORDER,
    GateioResilience.GET_FUTURES_ORDER
  };

  @Test
  void order_limiters_are_registered_for_spot_and_futures() {
    for (boolean isFutures : new boolean[] {false, true}) {
      Set<String> names =
          GateioResilience.createRegistries(isFutures).rateLimiters().getAllRateLimiters().stream()
              .map(RateLimiter::getName)
              .collect(Collectors.toSet());
      assertThat(names).contains(ORDER_LIMITERS);
    }
  }

  @Test
  void place_and_amend_quotas_are_counted_per_transport() {
    ResilienceRegistries spot = GateioResilience.createRegistries(false);
    assertQuota(spot, GateioResilience.PLACE_ORDER, 10, Duration.ofSeconds(1));
    assertQuota(spot, GateioResilience.WS_PLACE_ORDER, 10, Duration.ofSeconds(1));

    ResilienceRegistries futures = GateioResilience.createRegistries(true);
    assertQuota(futures, GateioResilience.PLACE_ORDER, 100, Duration.ofSeconds(1));
    assertQuota(futures, GateioResilience.WS_PLACE_ORDER, 100, Duration.ofSeconds(1));
  }

  @Test
  void cancel_and_get_order_quotas_do_not_depend_on_the_market() {
    for (boolean isFutures : new boolean[] {false, true}) {
      ResilienceRegistries registries = GateioResilience.createRegistries(isFutures);
      assertQuota(registries, GateioResilience.CANCEL_ORDER, 200, Duration.ofSeconds(1));
      assertQuota(registries, GateioResilience.WS_CANCEL_ORDER, 200, Duration.ofSeconds(1));
      assertQuota(registries, GateioResilience.WS_FUTURES_CANCEL_ORDER, 400, Duration.ofSeconds(1));
      assertQuota(registries, GateioResilience.GET_ORDER, 200, Duration.ofSeconds(10));
      assertQuota(registries, GateioResilience.GET_FUTURES_ORDER, 200, Duration.ofSeconds(10));
    }
  }

  @Test
  void rest_traffic_does_not_consume_the_web_socket_quota() {
    ResilienceRegistries registries = GateioResilience.createRegistries(false);

    RateLimiter restCancel = registries.rateLimiters().rateLimiter(GateioResilience.CANCEL_ORDER);
    assertThat(restCancel.acquirePermission(200)).isTrue();
    assertThat(restCancel.acquirePermission()).isFalse();
    assertThat(
            registries
                .rateLimiters()
                .rateLimiter(GateioResilience.WS_CANCEL_ORDER)
                .acquirePermission())
        .isTrue();
    assertThat(
            registries
                .rateLimiters()
                .rateLimiter(GateioResilience.WS_FUTURES_CANCEL_ORDER)
                .acquirePermission())
        .isTrue();

    RateLimiter restPlace = registries.rateLimiters().rateLimiter(GateioResilience.PLACE_ORDER);
    assertThat(restPlace.acquirePermission(10)).isTrue();
    assertThat(restPlace.acquirePermission()).isFalse();
    assertThat(
            registries
                .rateLimiters()
                .rateLimiter(GateioResilience.WS_PLACE_ORDER)
                .acquirePermission())
        .isTrue();
  }

  private static void assertQuota(
      ResilienceRegistries registries, String name, int permits, Duration refreshPeriod) {
    RateLimiter limiter = registries.rateLimiters().rateLimiter(name);
    assertThat(limiter.getRateLimiterConfig().getLimitForPeriod()).isEqualTo(permits);
    assertThat(limiter.getRateLimiterConfig().getLimitRefreshPeriod()).isEqualTo(refreshPeriod);
    assertThat(limiter.getRateLimiterConfig().getTimeoutDuration()).isEqualTo(Duration.ZERO);
  }
}
