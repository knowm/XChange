package info.bitrich.xchangestream.kalshi;

import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookDeltaMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookSnapshotMessage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.instrument.Instrument;

/**
 * Maintains the state of a single Kalshi order book from {@code orderbook_snapshot} and {@code
 * orderbook_delta} websocket messages.
 *
 * <p>The book is kept in YES space: YES bids are the bids, and NO bids are converted to YES asks at
 * {@code 1 - noPrice}.
 */
public class KalshiStreamingOrderBook {

  private final Instrument instrument;

  /** YES bids by price, best (highest) first. */
  private final TreeMap<BigDecimal, BigDecimal> bids = new TreeMap<>(Collections.reverseOrder());

  /** YES asks by price, best (lowest) first. */
  private final TreeMap<BigDecimal, BigDecimal> asks = new TreeMap<>();

  private boolean initialized = false;
  private Date lastUpdate = new Date();

  public KalshiStreamingOrderBook(Instrument instrument) {
    this.instrument = instrument;
  }

  public synchronized void applySnapshot(KalshiOrderbookSnapshotMessage snapshot) {
    bids.clear();
    asks.clear();
    if (snapshot.getYesBids() != null) {
      for (List<BigDecimal> level : snapshot.getYesBids()) {
        setLevel(bids, level.get(0), level.get(1));
      }
    }
    if (snapshot.getNoBids() != null) {
      for (List<BigDecimal> level : snapshot.getNoBids()) {
        setLevel(asks, BigDecimal.ONE.subtract(level.get(0)), level.get(1));
      }
    }
    initialized = true;
    lastUpdate = KalshiStreamingAdapters.adaptTimestamp(snapshot.getTsMs());
  }

  public synchronized void applyDelta(KalshiOrderbookDeltaMessage delta) {
    if (!initialized) {
      return; // wait for the initial snapshot
    }
    boolean yes = "yes".equalsIgnoreCase(delta.getSide());
    TreeMap<BigDecimal, BigDecimal> side = yes ? bids : asks;
    BigDecimal price = yes ? delta.getPrice() : BigDecimal.ONE.subtract(delta.getPrice());
    BigDecimal size = side.getOrDefault(price, BigDecimal.ZERO).add(delta.getDelta());
    setLevel(side, price, size);
    lastUpdate = KalshiStreamingAdapters.adaptTimestamp(delta.getTsMs());
  }

  public synchronized boolean isInitialized() {
    return initialized;
  }

  public synchronized OrderBook toOrderBook() {
    return new OrderBook(
        lastUpdate, toLimitOrders(asks, OrderType.ASK), toLimitOrders(bids, OrderType.BID));
  }

  private List<LimitOrder> toLimitOrders(Map<BigDecimal, BigDecimal> side, OrderType type) {
    List<LimitOrder> orders = new ArrayList<>(side.size());
    for (Map.Entry<BigDecimal, BigDecimal> level : side.entrySet()) {
      orders.add(
          new LimitOrder(type, level.getValue(), instrument, null, lastUpdate, level.getKey()));
    }
    return orders;
  }

  private static void setLevel(
      Map<BigDecimal, BigDecimal> side, BigDecimal price, BigDecimal size) {
    if (size == null || size.signum() <= 0) {
      side.remove(price);
    } else {
      side.put(price, size);
    }
  }
}
