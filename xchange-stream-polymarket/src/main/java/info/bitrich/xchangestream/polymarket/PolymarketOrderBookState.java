package info.bitrich.xchangestream.polymarket;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.instrument.Instrument;

/**
 * Maintains the order book of one CLOB token from the market channel's {@code book} snapshots and
 * {@code price_change} deltas.
 *
 * <p>Handled message shapes:
 *
 * <ul>
 *   <li>the initial snapshot: an array of {@code book} objects, one per subscribed asset id
 *   <li>{@code {"event_type":"book","asset_id":...,"bids":[...],"asks":[...]}} (also accepted with
 *       {@code buys}/{@code sells} keys)
 *   <li>{@code
 *       {"event_type":"price_change","price_changes":[{"asset_id":...,"price":...,"size":...,
 *       "side":"BUY"|"SELL"}]}} — batched shape with an asset id per entry
 *   <li>{@code {"event_type":"price_change","asset_id":...,"changes":[{"price":...,"size":...,
 *       "side":...}]}} — per-asset shape
 * </ul>
 */
class PolymarketOrderBookState {

  private final String assetId;
  private final TreeMap<BigDecimal, BigDecimal> bids = new TreeMap<>(Comparator.reverseOrder());
  private final TreeMap<BigDecimal, BigDecimal> asks = new TreeMap<>();
  private Date timestamp = new Date(0);

  PolymarketOrderBookState(String assetId) {
    this.assetId = assetId;
  }

  /** Applies one WebSocket message; messages for other asset ids are ignored. */
  synchronized void apply(JsonNode message) {
    if (message.isArray()) {
      for (JsonNode element : message) {
        apply(element);
      }
      return;
    }
    String eventType = message.path("event_type").asText();
    boolean looksLikeSnapshot =
        "book".equals(eventType) || message.has("bids") || message.has("buys");
    if (looksLikeSnapshot && assetId.equals(message.path("asset_id").asText())) {
      applySnapshot(message);
      return;
    }
    if ("price_change".equals(eventType)) {
      applyTimestamp(message);
      JsonNode batched = message.path("price_changes");
      if (batched.isArray()) {
        for (JsonNode change : batched) {
          if (assetId.equals(change.path("asset_id").asText())) {
            applyDelta(change);
          }
        }
      }
      JsonNode perAsset = message.path("changes");
      if (perAsset.isArray() && assetId.equals(message.path("asset_id").asText())) {
        for (JsonNode change : perAsset) {
          applyDelta(change);
        }
      }
    }
  }

  private void applySnapshot(JsonNode node) {
    applyTimestamp(node);
    bids.clear();
    asks.clear();
    readLevels(node.has("bids") ? node.path("bids") : node.path("buys"), bids);
    readLevels(node.has("asks") ? node.path("asks") : node.path("sells"), asks);
  }

  private static void readLevels(JsonNode levels, Map<BigDecimal, BigDecimal> side) {
    if (!levels.isArray()) {
      return;
    }
    for (JsonNode level : levels) {
      BigDecimal price = new BigDecimal(level.path("price").asText());
      BigDecimal size = new BigDecimal(level.path("size").asText());
      if (size.signum() != 0) {
        side.put(price, size);
      }
    }
  }

  private void applyDelta(JsonNode change) {
    BigDecimal price = new BigDecimal(change.path("price").asText());
    BigDecimal size = new BigDecimal(change.path("size").asText());
    Map<BigDecimal, BigDecimal> side = "BUY".equals(change.path("side").asText()) ? bids : asks;
    if (size.signum() == 0) {
      side.remove(price);
    } else {
      side.put(price, size);
    }
  }

  private void applyTimestamp(JsonNode node) {
    if (node.hasNonNull("timestamp")) {
      try {
        timestamp = new Date(Long.parseLong(node.get("timestamp").asText()));
      } catch (NumberFormatException ignored) {
        // keep the previous timestamp
      }
    }
  }

  synchronized boolean isEmpty() {
    return bids.isEmpty() && asks.isEmpty();
  }

  synchronized OrderBook toOrderBook(Instrument instrument) {
    List<LimitOrder> bidOrders = new ArrayList<>(bids.size());
    bids.forEach(
        (price, size) ->
            bidOrders.add(new LimitOrder(OrderType.BID, size, instrument, "", timestamp, price)));
    List<LimitOrder> askOrders = new ArrayList<>(asks.size());
    asks.forEach(
        (price, size) ->
            askOrders.add(new LimitOrder(OrderType.ASK, size, instrument, "", timestamp, price)));
    return new OrderBook(timestamp, askOrders, bidOrders);
  }
}
