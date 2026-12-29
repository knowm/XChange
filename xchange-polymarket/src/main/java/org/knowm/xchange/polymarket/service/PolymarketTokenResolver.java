package org.knowm.xchange.polymarket.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.knowm.xchange.polymarket.PolymarketGamma;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketGammaEvent;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketGammaMarket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dynamic instrument → CLOB token id resolver for Polymarket's rolling crypto up/down markets.
 *
 * <p>Polymarket runs series like {@code btc-updown-5m-<windowStart>} where every time window is a
 * fresh market with its own pair of (UP, DOWN) token ids. This resolver understands instrument
 * names of the form {@code <ASSET>-<N>M-<UP|DOWN>[/<COUNTER>]} (e.g. {@code BTC-5M-UP/USDC}), looks
 * the current window's event up via the Gamma API, and returns the token id of the requested
 * outcome.
 *
 * <p>Successful lookups are cached per (asset, period, window, direction); misses (HTTP errors, no
 * markets) are not cached, so a transient failure does not pin a negative result.
 */
public class PolymarketTokenResolver {

  private static final Logger LOG = LoggerFactory.getLogger(PolymarketTokenResolver.class);

  private static final Pattern INSTRUMENT_PATTERN =
      Pattern.compile("^([A-Z0-9]+)-(\\d+)M-(UP|DOWN)(?:/[A-Z0-9]+)?$", Pattern.CASE_INSENSITIVE);

  private final PolymarketGamma gamma;
  private final ObjectMapper mapper = new ObjectMapper();
  private final Map<String, String> cache = new ConcurrentHashMap<>();

  public PolymarketTokenResolver(PolymarketGamma gamma) {
    this.gamma = gamma;
  }

  /**
   * Returns the token id for the given instrument name at the given epoch seconds, or {@code null}
   * if it cannot be resolved (unrecognized instrument format, HTTP error, no market found).
   */
  public String resolveTokenId(String instrumentName, long epochSeconds) {
    Matcher matcher =
        instrumentName == null ? null : INSTRUMENT_PATTERN.matcher(instrumentName.trim());
    if (matcher == null || !matcher.matches()) {
      return null;
    }
    String asset = matcher.group(1).toLowerCase(Locale.ROOT);
    int periodMinutes = Integer.parseInt(matcher.group(2));
    String direction = matcher.group(3).toUpperCase(Locale.ROOT);

    long periodSeconds = periodMinutes * 60L;
    long windowStart = (epochSeconds / periodSeconds) * periodSeconds;
    String cacheKeyPrefix = asset + ":" + periodMinutes + ":" + windowStart + ":";
    String cached = cache.get(cacheKeyPrefix + direction);
    if (cached != null) {
      return cached;
    }

    String[] tokens = fetchUpDownTokens(asset, periodMinutes, windowStart);
    if (tokens == null || tokens.length == 0) {
      return null;
    }
    String up = tokens[0];
    String down = tokens.length > 1 ? tokens[1] : tokens[0];
    cache.put(cacheKeyPrefix + "UP", up);
    cache.put(cacheKeyPrefix + "DOWN", down);
    return "UP".equals(direction) ? up : down;
  }

  private String[] fetchUpDownTokens(String asset, int periodMinutes, long windowStart) {
    String slug = asset + "-updown-" + periodMinutes + "m-" + windowStart;
    try {
      PolymarketGammaEvent event = gamma.getEventBySlug(slug);
      if (event == null || event.getMarkets() == null || event.getMarkets().isEmpty()) {
        return null;
      }
      PolymarketGammaMarket market = event.getMarkets().get(0);
      if (market.getClobTokenIds() == null) {
        return null;
      }
      // The Gamma API returns clobTokenIds as a JSON-encoded string ("[...]") inside the JSON.
      JsonNode parsed = mapper.readTree(market.getClobTokenIds());
      if (!parsed.isArray() || parsed.isEmpty()) {
        return null;
      }
      String[] out = new String[parsed.size()];
      for (int i = 0; i < parsed.size(); i++) {
        out[i] = parsed.get(i).asText();
      }
      return out;
    } catch (Exception e) {
      LOG.warn("Failed to resolve Polymarket token ids for {}: {}", slug, e.toString());
      return null;
    }
  }
}
