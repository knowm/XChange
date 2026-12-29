package org.knowm.xchange.kalshi.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Estimates the offset between the local clock and Kalshi's server clock.
 *
 * <p>Kalshi rejects signed requests whose timestamp is more than 30 seconds away from its server
 * time, so hosts with a drifting clock cannot trade without correction. This class periodically
 * reads the {@code Date} response header of the unauthenticated {@code GET /exchange/status}
 * endpoint and caches the resulting offset. If calibration fails (for example because the host is
 * offline), the local clock is used unchanged.
 */
public class KalshiClockSync {

  private static final Logger LOG = LoggerFactory.getLogger(KalshiClockSync.class);

  private static final Duration REFRESH_INTERVAL = Duration.ofMinutes(5);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

  private final URI statusUri;
  private final HttpClient httpClient;

  private volatile long offsetMillis = 0;
  private volatile long nextRefreshMillis = 0;

  public KalshiClockSync(String baseUrl) {
    this.statusUri = URI.create(baseUrl + "/trade-api/v2/exchange/status");
    this.httpClient = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build();
  }

  /** Returns the current time in milliseconds, calibrated to Kalshi's server clock. */
  public long currentTimeMillis() {
    if (System.currentTimeMillis() >= nextRefreshMillis) {
      refresh();
    }
    return System.currentTimeMillis() + offsetMillis;
  }

  private synchronized void refresh() {
    long now = System.currentTimeMillis();
    if (now < nextRefreshMillis) {
      return; // another thread refreshed while we were waiting for the lock
    }
    nextRefreshMillis = now + REFRESH_INTERVAL.toMillis();
    try {
      HttpRequest request =
          HttpRequest.newBuilder(statusUri).timeout(REQUEST_TIMEOUT).GET().build();
      HttpResponse<Void> response =
          httpClient.send(request, HttpResponse.BodyHandlers.discarding());
      Optional<String> dateHeader = response.headers().firstValue("date");
      if (dateHeader.isPresent()) {
        long serverMillis =
            ZonedDateTime.parse(dateHeader.get(), DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli();
        offsetMillis = serverMillis - System.currentTimeMillis();
        LOG.debug("Kalshi clock offset calibrated to {} ms", offsetMillis);
      } else {
        LOG.debug(
            "Kalshi clock calibration response had no Date header; keeping offset {} ms",
            offsetMillis);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      LOG.warn("Kalshi clock calibration interrupted; falling back to the local clock");
    } catch (Exception e) {
      LOG.warn(
          "Kalshi clock calibration failed ({}); falling back to the local clock", e.toString());
    }
  }
}
