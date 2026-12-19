package info.bitrich.xchangestream.gateio;

import static org.knowm.xchange.gateio.GateioAdapters.convertContractSizeToVolume;

import info.bitrich.xchangestream.gateio.dto.response.balance.BalancePayload;
import info.bitrich.xchangestream.gateio.dto.response.balance.GateioSingleSpotBalanceNotification;
import info.bitrich.xchangestream.gateio.dto.response.funding.GateioSingleTickerAndFundingNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioSingleOrderFuturesNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioSingleOrderSpotNotification;
import info.bitrich.xchangestream.gateio.dto.response.orderbook.*;
import info.bitrich.xchangestream.gateio.dto.response.position.FuturesPositionPayload;
import info.bitrich.xchangestream.gateio.dto.response.position.GateioSingleFuturesPositionNotification;
import info.bitrich.xchangestream.gateio.dto.response.ticker.GateioTickerNotification;
import info.bitrich.xchangestream.gateio.dto.response.ticker.TickerPayload;
import info.bitrich.xchangestream.gateio.dto.response.trade.GateioTradeNotification;
import info.bitrich.xchangestream.gateio.dto.response.trade.TradeFuturesPayload;
import info.bitrich.xchangestream.gateio.dto.response.trade.TradePayload;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.GateioSingleUserTradeNotification;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.UserTradePayload;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.marketdata.*;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.UserTrade;
import org.knowm.xchange.gateio.GateioAdapters;
import org.knowm.xchange.gateio.dto.marketdata.GateioFundingInfo;
import org.knowm.xchange.gateio.dto.marketdata.GateioFuturesTickerAndFunding;
import org.knowm.xchange.instrument.Instrument;

@UtilityClass
public class GateioStreamingAdapters {

  public Ticker toTicker(GateioTickerNotification notification) {
    TickerPayload tickerPayload = notification.getResult();

    return new Ticker.Builder()
        .timestamp(Date.from(notification.getTimeMs()))
        .instrument(tickerPayload.getCurrencyPair())
        .last(tickerPayload.getLastPrice())
        .ask(tickerPayload.getLowestAsk())
        .bid(tickerPayload.getHighestBid())
        .percentageChange(tickerPayload.getChangePercent24h())
        .volume(tickerPayload.getBaseVolume())
        .quoteVolume(tickerPayload.getQuoteVolume())
        .high(tickerPayload.getHighPrice24h())
        .low(tickerPayload.getLowPrice24h())
        .build();
  }

  public Trade toTrade(GateioTradeNotification notification) {
    return toTrade(notification.getResult());
  }

  public Trade toTrade(TradePayload tradePayload) {
    return Trade.builder()
        .type(tradePayload.getSide())
        .originalAmount(tradePayload.getAmount().stripTrailingZeros())
        .instrument(tradePayload.getCurrencyPair())
        .price(tradePayload.getPrice().stripTrailingZeros())
        .timestamp(Date.from(tradePayload.getTimeMs()))
        .id(String.valueOf(tradePayload.getId()))
        .build();
  }

  public static Trade toTradeFutures(TradeFuturesPayload payload) {
    return Trade.builder()
        .originalAmount(payload.getSize().abs().stripTrailingZeros())
        .price(payload.getPrice().stripTrailingZeros())
        .timestamp(Date.from(payload.getTimeMs()))
        .id(String.valueOf(payload.getId()))
        .type(payload.getSize().signum() < 0 ? OrderType.ASK : OrderType.BID)
        .build();
  }

  public UserTrade toUserTrade(GateioSingleUserTradeNotification notification) {
    UserTradePayload userTradePayload = notification.getResult();
    boolean paidInGateToken =
        GateioAdapters.isFeePaidInGateToken(userTradePayload.getFee(), userTradePayload.getGtFee());

    return UserTrade.builder()
        .type(userTradePayload.getSide())
        .originalAmount(userTradePayload.getAmount())
        .instrument(userTradePayload.getCurrencyPair())
        .price(userTradePayload.getPrice())
        .timestamp(Date.from(userTradePayload.getTimeMs()))
        .id(String.valueOf(userTradePayload.getId()))
        .orderId(String.valueOf(userTradePayload.getOrderId()))
        .feeAmount(paidInGateToken ? userTradePayload.getGtFee() : userTradePayload.getFee())
        .feeCurrency(paidInGateToken ? Currency.GT : userTradePayload.getFeeCurrency())
        .orderUserReference(userTradePayload.getRemark())
        .build();
  }

  public Order toOrder(GateioSingleOrderSpotNotification notification) {
    return GateioAdapters.toOrder(notification.getResult());
  }

  public Order toOrder(
      GateioSingleOrderFuturesNotification notification, BigDecimal contractValue) {
    return GateioAdapters.toOrder(notification.getResult(), contractValue);
  }

  /**
   * Maps a {@code futures.positions} update to {@link OpenPosition}. The side comes from {@code
   * mode} in dual (hedge) mode and from the size sign in single mode — the same rule as the REST
   * adapter; {@code size} is in contracts and converted with the contract value. The WebSocket
   * payload carries no unrealised PnL, so it stays null here (unlike the REST mapping).
   */
  public OpenPosition toOpenPosition(
      GateioSingleFuturesPositionNotification notification, BigDecimal contractValue) {
    FuturesPositionPayload position = notification.getResult();
    BigDecimal size = position.getSize() == null ? BigDecimal.ZERO : position.getSize();
    BigDecimal volume =
        contractValue == null ? size.abs() : convertContractSizeToVolume(size.abs(), contractValue);
    return OpenPosition.builder()
        .instrument(position.getContract())
        .type(GateioAdapters.toOpenPositionType(position.getMode(), size))
        .marginMode(
            GateioAdapters.toMarginMode(position.getPosMarginMode(), position.getLeverage()))
        .size(volume)
        .price(position.getEntryPrice())
        .liquidationPrice(position.getLiqPrice())
        .updatedAt(position.getTimeMs() != null ? position.getTimeMs() : notification.getTimeMs())
        .build();
  }

  public Balance toBalance(GateioSingleSpotBalanceNotification notification) {
    BalancePayload balancePayload = notification.getResult();

    return new Balance.Builder()
        .currency(balancePayload.getCurrency())
        .total(balancePayload.getTotal())
        .available(balancePayload.getAvailable())
        .frozen(balancePayload.getFreeze())
        .timestamp(Date.from(balancePayload.getTimeMs()))
        .build();
  }

  public OrderBook toOrderBook(GateioOrderBookNotification notification) {
    OrderBookPayload orderBookPayload = notification.getResult();

    Stream<LimitOrder> asks =
        orderBookPayload.getAsks().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.ASK,
                        priceSizeEntry.getSize(),
                        orderBookPayload.getCurrencyPair(),
                        null,
                        null,
                        priceSizeEntry.getPrice()));

    Stream<LimitOrder> bids =
        orderBookPayload.getBids().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.BID,
                        priceSizeEntry.getSize(),
                        orderBookPayload.getCurrencyPair(),
                        null,
                        null,
                        priceSizeEntry.getPrice()));

    return new OrderBook(Date.from(orderBookPayload.getTimestamp()), asks, bids);
  }

  public OrderBook toOrderBookV2Futures(
      GateioOrderBookV2FuturesNotification notification, BigDecimal contractValue) {
    OrderBookV2FuturesResponse orderBookPayload = notification.getResult();
    Date timestamp = Date.from(orderBookPayload.getTimestamp());
    Stream<LimitOrder> asks =
        orderBookPayload.getAsks().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.ASK,
                        convertContractSizeToVolume(priceSizeEntry.getSize(), contractValue),
                        orderBookPayload.getInstrument(),
                        null,
                        timestamp,
                        priceSizeEntry.getPrice()));

    Stream<LimitOrder> bids =
        orderBookPayload.getBids().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.BID,
                        convertContractSizeToVolume(priceSizeEntry.getSize(), contractValue),
                        orderBookPayload.getInstrument(),
                        null,
                        timestamp,
                        priceSizeEntry.getPrice()));

    return new OrderBook(timestamp, asks, bids);
  }

  public OrderBook toOrderBookV2(GateioOrderBookV2Notification notification) {
    OrderBookV2Response orderBookPayload = notification.getResult();
    Date timestamp = Date.from(orderBookPayload.getTimestamp());
    Stream<LimitOrder> asks =
        orderBookPayload.getAsks().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.ASK,
                        priceSizeEntry.getSize(),
                        orderBookPayload.getInstrument(),
                        null,
                        timestamp,
                        priceSizeEntry.getPrice()));

    Stream<LimitOrder> bids =
        orderBookPayload.getBids().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.BID,
                        priceSizeEntry.getSize(),
                        orderBookPayload.getInstrument(),
                        null,
                        timestamp,
                        priceSizeEntry.getPrice()));

    return new OrderBook(timestamp, asks, bids);
  }

  public static List<OrderBookUpdate> adaptOrderBookFuturesUpdates(
      Instrument instrument, OrderBookV2FuturesResponse response, BigDecimal contractValue) {
    List<OrderBookUpdate> orderBookUpdates = new ArrayList<>();
    Date timestamp = Date.from(response.getTimestamp());
    for (OrderBookV2Response.PriceSizeEntry ask : response.getAsks()) {
      BigDecimal volume = convertContractSizeToVolume(ask.getSize(), contractValue);
      OrderBookUpdate o =
          new OrderBookUpdate(OrderType.ASK, volume, instrument, ask.getPrice(), timestamp, volume);
      orderBookUpdates.add(o);
    }
    for (OrderBookV2Response.PriceSizeEntry bid : response.getBids()) {
      BigDecimal volume = convertContractSizeToVolume(bid.getSize(), contractValue);
      OrderBookUpdate o =
          new OrderBookUpdate(OrderType.BID, volume, instrument, bid.getPrice(), timestamp, volume);
      orderBookUpdates.add(o);
    }
    return orderBookUpdates;
  }

  public static List<OrderBookUpdate> adaptOrderBookUpdates(
      Instrument instrument, OrderBookV2Response response) {
    List<OrderBookUpdate> orderBookUpdates = new ArrayList<>();
    Date timestamp = Date.from(response.getTimestamp());
    for (OrderBookV2Response.PriceSizeEntry ask : response.getAsks()) {
      OrderBookUpdate o =
          new OrderBookUpdate(
              OrderType.ASK, ask.getSize(), instrument, ask.getPrice(), timestamp, ask.getSize());
      orderBookUpdates.add(o);
    }
    for (OrderBookV2Response.PriceSizeEntry bid : response.getBids()) {
      OrderBookUpdate o =
          new OrderBookUpdate(
              OrderType.BID, bid.getSize(), instrument, bid.getPrice(), timestamp, bid.getSize());
      orderBookUpdates.add(o);
    }
    return orderBookUpdates;
  }

  public static FundingRate toFunding(
      GateioSingleTickerAndFundingNotification gateioSingleTickerAndFundingNotification,
      GateioFundingInfo gateioFundingInfo) {
    BigDecimal fundingRate = gateioSingleTickerAndFundingNotification.getResult().getFundingRate();

    return new FundingRate.Builder()
        .instrument(gateioSingleTickerAndFundingNotification.getResult().getContract())
        .fundingRate1h(
            fundingRate.divide(
                BigDecimal.valueOf(gateioFundingInfo.getFunding_interval().getHours()),
                fundingRate.scale(),
                RoundingMode.HALF_EVEN))
        .fundingRate(fundingRate)
        .fundingRateDate(Date.from(gateioFundingInfo.getFunding_next_apply()))
        .fundingRateInterval(gateioFundingInfo.getFunding_interval())
        .build();
  }

  public static Ticker toTickerFutures(GateioSingleTickerAndFundingNotification notification) {
    GateioFuturesTickerAndFunding payload = notification.getResult();

    return new Ticker.Builder()
        .timestamp(Date.from(notification.getTimeMs()))
        .instrument(payload.getContract())
        .last(payload.getLastPrice())
        .percentageChange(payload.getChangePercentage24h())
        .volume(payload.getVolume24hBase())
        .quoteVolume(payload.getVolume24hQuote())
        .high(payload.getHigh24h())
        .low(payload.getLow24h())
        .build();
  }

  public static OrderBookTicker toOrderBookTicker(GateioOrderBookTickerResponse response) {
    return OrderBookTicker.builder()
        .timestamp(response.getTimestamp())
        .bidPrice(response.getBidPrice())
        .bidSize(response.getBidSize())
        .askPrice(response.getAskPrice())
        .askSize(response.getAskSize())
        .build();
  }
}
