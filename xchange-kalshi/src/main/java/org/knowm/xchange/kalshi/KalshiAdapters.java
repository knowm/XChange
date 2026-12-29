package org.knowm.xchange.kalshi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order.OrderStatus;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.AccountInfo;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.account.Wallet;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.OpenOrders;
import org.knowm.xchange.dto.trade.UserTrade;
import org.knowm.xchange.dto.trade.UserTrades;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.kalshi.dto.account.KalshiBalanceResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarket;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiOrderbook;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiTrade;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderRequest;
import org.knowm.xchange.kalshi.dto.trade.KalshiFill;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrder;

/**
 * Converts between Kalshi API types and XChange types.
 *
 * <p>A Kalshi market is represented as a {@link CurrencyPair} whose base currency code is the
 * Kalshi market ticker and whose counter currency is USD. All prices are YES prices in dollars
 * between 0 and 1: a {@link OrderType#BID} buys YES contracts and a {@link OrderType#ASK} sells
 * them.
 */
public final class KalshiAdapters {

  /** Number of decimal places accepted for prices by the Kalshi API. */
  private static final int PRICE_SCALE = 4;

  /** Number of decimal places accepted for contract counts by the Kalshi API. */
  private static final int COUNT_SCALE = 2;

  private KalshiAdapters() {}

  public static CurrencyPair adaptInstrument(String marketTicker) {
    return new CurrencyPair(Currency.getInstance(marketTicker), Currency.USD);
  }

  public static String adaptMarketTicker(Instrument instrument) {
    return instrument.getBase().getCurrencyCode();
  }

  /**
   * Adapts a Kalshi order book to YES space. Kalshi books only contain resting buy orders, so the
   * bids are the YES bids while the asks are derived from the NO bids at {@code 1 - noPrice}.
   */
  public static OrderBook adaptOrderBook(KalshiOrderbook orderbook, Instrument instrument) {
    Date timestamp = new Date();
    List<LimitOrder> bids = new ArrayList<>();
    List<LimitOrder> asks = new ArrayList<>();
    if (orderbook != null && orderbook.getYesBids() != null) {
      for (List<BigDecimal> level : orderbook.getYesBids()) {
        bids.add(
            new LimitOrder(OrderType.BID, level.get(1), instrument, null, timestamp, level.get(0)));
      }
    }
    if (orderbook != null && orderbook.getNoBids() != null) {
      for (List<BigDecimal> level : orderbook.getNoBids()) {
        BigDecimal yesPrice = BigDecimal.ONE.subtract(level.get(0));
        asks.add(
            new LimitOrder(OrderType.ASK, level.get(1), instrument, null, timestamp, yesPrice));
      }
    }
    // Kalshi returns levels sorted ascending by price (best bid of each side last). OrderBook
    // expects bids descending and asks ascending; the NO->YES conversion flips the ask ordering.
    Collections.reverse(bids);
    Collections.reverse(asks);
    return new OrderBook(timestamp, asks, bids);
  }

  public static Ticker adaptTicker(KalshiMarket market, Instrument instrument) {
    return new Ticker.Builder()
        .instrument(instrument)
        .bid(market.getYesBid())
        .ask(market.getYesAsk())
        .last(market.getLastPrice())
        .open(market.getPreviousPrice())
        .bidSize(market.getYesBidSize())
        .askSize(market.getYesAskSize())
        .volume(market.getVolume())
        .build();
  }

  public static Trades adaptTrades(List<KalshiTrade> kalshiTrades, Instrument instrument) {
    List<Trade> trades = new ArrayList<>();
    if (kalshiTrades != null) {
      for (KalshiTrade kalshiTrade : kalshiTrades) {
        trades.add(
            Trade.builder()
                .id(kalshiTrade.getTradeId())
                .instrument(instrument)
                .type(adaptOrderType(kalshiTrade.getTakerBookSide()))
                .originalAmount(kalshiTrade.getCount())
                .price(kalshiTrade.getYesPrice())
                .timestamp(parseTime(kalshiTrade.getCreatedTime()))
                .build());
      }
    }
    return new Trades(trades, Trades.TradeSortType.SortByTimestamp);
  }

  public static AccountInfo adaptAccountInfo(KalshiBalanceResponse balanceResponse) {
    BigDecimal available = balanceResponse.getBalanceDollars();
    if (available == null && balanceResponse.getBalanceCents() != null) {
      available =
          BigDecimal.valueOf(balanceResponse.getBalanceCents())
              .divide(BigDecimal.valueOf(100), 2, RoundingMode.UNNECESSARY);
    }
    if (available == null) {
      available = BigDecimal.ZERO;
    }
    Balance balance = new Balance(Currency.USD, available, available);
    return new AccountInfo(Wallet.Builder.from(Collections.singletonList(balance)).build());
  }

  public static LimitOrder adaptOrder(KalshiOrder order) {
    return new LimitOrder.Builder(
            adaptOrderType(order.getBookSide()), adaptInstrument(order.getTicker()))
        .id(order.getOrderId())
        .userReference(order.getClientOrderId())
        .limitPrice(order.getYesPrice())
        .originalAmount(order.getInitialCount())
        .cumulativeAmount(order.getFillCount())
        .remainingAmount(order.getRemainingCount())
        .orderStatus(adaptOrderStatus(order.getStatus(), order.getFillCount()))
        .timestamp(parseTime(order.getCreatedTime()))
        .build();
  }

  public static OpenOrders adaptOpenOrders(List<KalshiOrder> orders) {
    if (orders == null) {
      return new OpenOrders(Collections.emptyList());
    }
    return new OpenOrders(
        orders.stream().map(KalshiAdapters::adaptOrder).collect(Collectors.toList()));
  }

  public static UserTrades adaptFills(List<KalshiFill> fills) {
    List<UserTrade> userTrades = new ArrayList<>();
    if (fills != null) {
      for (KalshiFill fill : fills) {
        userTrades.add(
            UserTrade.builder()
                .id(fill.getFillId())
                .orderId(fill.getOrderId())
                .instrument(adaptInstrument(fill.getTicker()))
                .type(adaptOrderType(fill.getBookSide()))
                .originalAmount(fill.getCount())
                .price(fill.getYesPrice())
                .feeAmount(fill.getFeeCost())
                .feeCurrency(Currency.USD)
                .timestamp(parseTime(fill.getCreatedTime()))
                .build());
      }
    }
    return new UserTrades(userTrades, Trades.TradeSortType.SortByTimestamp);
  }

  /**
   * Builds a Kalshi order creation request from a {@link LimitOrder}. The limit price is the YES
   * price in dollars; the amount is the number of contracts. Time in force and post-only behavior
   * can be selected with {@link KalshiOrderFlags}.
   */
  public static KalshiCreateOrderRequest adaptCreateOrderRequest(LimitOrder order) {
    String timeInForce = "good_till_canceled";
    if (order.hasFlag(KalshiOrderFlags.IMMEDIATE_OR_CANCEL)) {
      timeInForce = "immediate_or_cancel";
    } else if (order.hasFlag(KalshiOrderFlags.FILL_OR_KILL)) {
      timeInForce = "fill_or_kill";
    }
    return KalshiCreateOrderRequest.builder()
        .ticker(adaptMarketTicker(order.getInstrument()))
        .clientOrderId(order.getUserReference())
        .side(order.getType() == OrderType.BID ? "bid" : "ask")
        .count(formatCount(order.getOriginalAmount()))
        .price(formatPrice(order.getLimitPrice()))
        .timeInForce(timeInForce)
        .postOnly(order.hasFlag(KalshiOrderFlags.POST_ONLY) ? Boolean.TRUE : null)
        .selfTradePreventionType("taker_at_cross")
        .build();
  }

  public static OrderType adaptOrderType(String bookSide) {
    return "ask".equalsIgnoreCase(bookSide) ? OrderType.ASK : OrderType.BID;
  }

  public static OrderStatus adaptOrderStatus(String status, BigDecimal fillCount) {
    if (status == null) {
      return OrderStatus.UNKNOWN;
    }
    switch (status) {
      case "resting":
        return fillCount != null && fillCount.signum() > 0
            ? OrderStatus.PARTIALLY_FILLED
            : OrderStatus.OPEN;
      case "executed":
        return OrderStatus.FILLED;
      case "canceled":
        return OrderStatus.CANCELED;
      default:
        return OrderStatus.UNKNOWN;
    }
  }

  public static Date parseTime(String rfc3339) {
    return rfc3339 == null ? null : Date.from(OffsetDateTime.parse(rfc3339).toInstant());
  }

  static String formatPrice(BigDecimal price) {
    if (price == null) {
      throw new IllegalArgumentException("Limit price is required");
    }
    if (price.signum() <= 0 || price.compareTo(BigDecimal.ONE) >= 0) {
      throw new IllegalArgumentException(
          "Kalshi prices must be between 0 and 1 exclusive: " + price);
    }
    if (price.stripTrailingZeros().scale() > PRICE_SCALE) {
      throw new IllegalArgumentException(
          "Kalshi prices support at most " + PRICE_SCALE + " decimal places: " + price);
    }
    return price.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY).toPlainString();
  }

  static String formatCount(BigDecimal count) {
    if (count == null || count.signum() <= 0) {
      throw new IllegalArgumentException("Order amount must be positive: " + count);
    }
    if (count.stripTrailingZeros().scale() > COUNT_SCALE) {
      throw new IllegalArgumentException(
          "Kalshi contract counts support at most " + COUNT_SCALE + " decimal places: " + count);
    }
    return count.setScale(COUNT_SCALE, RoundingMode.UNNECESSARY).toPlainString();
  }
}
