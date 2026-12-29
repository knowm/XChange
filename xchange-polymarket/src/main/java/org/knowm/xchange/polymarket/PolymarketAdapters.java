package org.knowm.xchange.polymarket;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketOrderBook;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketPriceLevel;
import org.knowm.xchange.polymarket.dto.trade.PolymarketClobOrder;

/** Converts Polymarket wire models to XChange models. */
public final class PolymarketAdapters {

  private PolymarketAdapters() {}

  public static OrderBook adaptOrderBook(PolymarketOrderBook book, Instrument instrument) {
    Date timestamp =
        book.getTimestamp() == null ? null : new Date(Long.parseLong(book.getTimestamp()));
    List<LimitOrder> bids = adaptLevels(book.getBids(), OrderType.BID, instrument, timestamp);
    List<LimitOrder> asks = adaptLevels(book.getAsks(), OrderType.ASK, instrument, timestamp);
    // Polymarket returns both sides sorted away from the touch; OrderBook expects best-first.
    bids.sort((a, b) -> b.getLimitPrice().compareTo(a.getLimitPrice()));
    asks.sort((a, b) -> a.getLimitPrice().compareTo(b.getLimitPrice()));
    return new OrderBook(timestamp, asks, bids);
  }

  private static List<LimitOrder> adaptLevels(
      List<PolymarketPriceLevel> levels, OrderType type, Instrument instrument, Date timestamp) {
    List<LimitOrder> orders = new ArrayList<>();
    if (levels == null) {
      return orders;
    }
    for (PolymarketPriceLevel level : levels) {
      orders.add(
          new LimitOrder(type, level.getSize(), instrument, "", timestamp, level.getPrice()));
    }
    return orders;
  }

  public static Order.OrderStatus adaptOrderStatus(String status) {
    if (status == null) {
      return Order.OrderStatus.UNKNOWN;
    }
    switch (status.toUpperCase(Locale.ROOT)) {
      case "MATCHED":
      case "FILLED":
        return Order.OrderStatus.FILLED;
      case "LIVE":
      case "OPEN":
      case "DELAYED":
        return Order.OrderStatus.OPEN;
      case "CANCELED":
      case "CANCELLED":
        return Order.OrderStatus.CANCELED;
      case "UNMATCHED":
      case "REJECTED":
        return Order.OrderStatus.REJECTED;
      default:
        return Order.OrderStatus.UNKNOWN;
    }
  }

  /**
   * Adapts a data-API order to a {@link LimitOrder}. Polymarket identifies the traded market by
   * CLOB token id ({@code asset_id}); lacking a reverse mapping to the caller's instrument naming,
   * the instrument is rendered as {@code <asset_id>/USDC}.
   */
  public static LimitOrder adaptOrder(PolymarketClobOrder order, String orderId) {
    boolean isBuy = order.getSide() == null || "BUY".equalsIgnoreCase(order.getSide());
    BigDecimal price = order.getPrice() == null ? BigDecimal.ZERO : order.getPrice();
    Instrument instrument =
        order.getAssetId() == null
            ? null
            : new CurrencyPair(new Currency(order.getAssetId()), Currency.USDC);
    LimitOrder.Builder builder =
        new LimitOrder.Builder(isBuy ? OrderType.BID : OrderType.ASK, instrument)
            .id(order.getId() != null ? order.getId() : orderId)
            .originalAmount(order.getOriginalSize())
            .cumulativeAmount(order.getSizeMatched())
            .averagePrice(price)
            .limitPrice(price)
            .orderStatus(adaptOrderStatus(order.getStatus()));
    if (order.getCreatedAt() != null) {
      builder.timestamp(new Date(order.getCreatedAt() * 1000L));
    }
    return builder.build();
  }
}
