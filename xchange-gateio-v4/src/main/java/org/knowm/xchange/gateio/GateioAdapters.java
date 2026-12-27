package org.knowm.xchange.gateio;

import static org.knowm.xchange.dto.trade.OrderHedgeMode.TWOWAY;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.experimental.UtilityClass;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderStatus;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.FundingRecord;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.marketdata.CandleStick;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.OrderHedgeMode;
import org.knowm.xchange.dto.trade.UserTrade;
import org.knowm.xchange.gateio.dto.account.GateioAccountBookRecord;
import org.knowm.xchange.gateio.dto.account.GateioWithdrawalRequest;
import org.knowm.xchange.gateio.dto.marketdata.*;
import org.knowm.xchange.gateio.dto.trade.*;
import org.knowm.xchange.gateio.service.params.GateioWithdrawFundsParams;
import org.knowm.xchange.instrument.Instrument;

@UtilityClass
public class GateioAdapters {

  public final BigDecimal PARTIALLY_FILLED_SCALE = new BigDecimal("0.1");

  public static String toGateioInstrument(Instrument instrument) {
    if (instrument == null) {
      return null;
    } else {
      return String.format(
              "%s_%s",
              instrument.getBase().getCurrencyCode(), instrument.getCounter().getCurrencyCode())
          .toUpperCase(Locale.ROOT);
    }
  }

  public static Instrument fromGateioInstrument(String gateIoInstrument, boolean isFuture) {
    String xchangeInstrument = gateIoInstrument.replace("_", "/");
    if (isFuture) {
      if (!xchangeInstrument.contains("/")) {
        // for futures, it might be just "BTC" or "BTC_USDT"
        return new FuturesContract(xchangeInstrument + "/USDT/PERP");
      }
      return new FuturesContract(new CurrencyPair(xchangeInstrument), "PERP");
    }
    if (!xchangeInstrument.contains("/")) {
      return null;
    }
    return new CurrencyPair(xchangeInstrument);
  }

  public static OrderBook toOrderBook(GateioOrderBook gateioOrderBook, Instrument instrument) {
    List<LimitOrder> asks =
        gateioOrderBook.getAsks().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.ASK,
                        priceSizeEntry.getSize(),
                        instrument,
                        null,
                        null,
                        priceSizeEntry.getPrice()))
            .collect(Collectors.toList());

    List<LimitOrder> bids =
        gateioOrderBook.getBids().stream()
            .map(
                priceSizeEntry ->
                    new LimitOrder(
                        OrderType.BID,
                        priceSizeEntry.getSize(),
                        instrument,
                        null,
                        null,
                        priceSizeEntry.getPrice()))
            .collect(Collectors.toList());

    return new OrderBook(Date.from(gateioOrderBook.getGeneratedAt()), asks, bids);
  }

  public static InstrumentMetaData currencyPairToInstrumentMetaData(
      GateioCurrencyPairDetails gateioCurrencyPairDetails) {
    return InstrumentMetaData.builder()
        .tradingFee(percentToFraction(gateioCurrencyPairDetails.getFee()))
        .minimumAmount(gateioCurrencyPairDetails.getMinAssetAmount())
        .counterMinimumAmount(gateioCurrencyPairDetails.getMinQuoteAmount())
        .maximumAmount(gateioCurrencyPairDetails.getMaxAssetAmount())
        .counterMaximumAmount(gateioCurrencyPairDetails.getMaxQuoteAmount())
        .volumeScale(gateioCurrencyPairDetails.getAssetScale())
        .priceScale(gateioCurrencyPairDetails.getQuoteScale())
        .amountStepSize(stepSizeFromScale(gateioCurrencyPairDetails.getAssetScale()))
        .priceStepSize(stepSizeFromScale(gateioCurrencyPairDetails.getQuoteScale()))
        // Gate accepts spot market orders (type=market, tif=ioc); the market_order_size_max field
        // is zero even for ordinary pairs, so it cannot be used as a capability flag
        .marketOrderEnabled(true)
        .status(
            mapSpotTradeStatus(
                gateioCurrencyPairDetails.getTradeStatus(), gateioCurrencyPairDetails.getType()))
        .listingDate(resolveSpotListingDate(gateioCurrencyPairDetails))
        .delistingDate(nullUnlessEpoch(gateioCurrencyPairDetails.getDelistingTime()))
        .build();
  }

  /**
   * Gate.io spot currency pairs report only the decimal precision of amounts and prices, so the
   * step size is the last allowed decimal: 10^-precision.
   *
   * @param scale number of decimal places reported by the exchange, may be missing
   * @return the step size, or null if the precision is not reported
   */
  private static BigDecimal stepSizeFromScale(Integer scale) {
    return scale == null ? null : BigDecimal.ONE.movePointLeft(scale);
  }

  /**
   * Maps a raw Gate.io spot pair {@code trade_status} to an {@link InstrumentStatus}. A {@code
   * sellable} pair is in the pre-delisting window where buys are disabled and users can still exit,
   * so it maps to {@link InstrumentStatus#DELISTING}. An untradable pair is a pending listing when
   * it is of the {@code premarket} type, otherwise the pair has been halted.
   *
   * @param raw the raw trade_status string from the exchange, may be null
   * @param type the pair type ({@code normal} or {@code premarket}), may be null
   * @return the mapped status, null when the exchange reports no status, or {@link
   *     InstrumentStatus#UNKNOWN} for a reported but unmapped value
   */
  static InstrumentStatus mapSpotTradeStatus(String raw, String type) {
    if (raw == null) {
      return null;
    }
    switch (raw) {
      case "tradable":
      case "buyable":
        return InstrumentStatus.TRADING;
      case "sellable":
        return InstrumentStatus.DELISTING;
      case "untradable":
        return "premarket".equals(type)
            ? InstrumentStatus.PENDING_LISTING
            : InstrumentStatus.HALTED;
      default:
        return InstrumentStatus.UNKNOWN;
    }
  }

  /**
   * Converts a Gate.io percentage rate into the fraction {@link InstrumentMetaData#tradingFee}
   * expects: the spot pair {@code fee} of {@code 0.2} is the 0,2% the {@code /spot/fee} endpoint
   * reports as {@code 0.002}. Futures {@code taker_fee_rate} already arrives as a fraction and must
   * not be converted.
   *
   * @param percent the rate in percent, may be null
   * @return the rate as a fraction, or null when the exchange sent no value
   */
  private static BigDecimal percentToFraction(BigDecimal percent) {
    return percent == null ? null : percent.movePointLeft(2);
  }

  /**
   * Multiplies two contract size values, keeping the sentinel {@code null} when either side is
   * absent instead of throwing on a delisted instrument with incomplete detail fields.
   *
   * @param amount the amount, may be null
   * @param multiplier the quanto multiplier, may be null
   * @return the product, or null when either value is missing
   */
  private static BigDecimal multiplyOrNull(BigDecimal amount, BigDecimal multiplier) {
    return amount == null || multiplier == null
        ? null
        : amount.multiply(multiplier).stripTrailingZeros();
  }

  /**
   * Maps a pair or contract date to null when absent or epoch zero: Gate reports {@code 0} in pair
   * and contract details to mean "no date", which must never surface as a bogus 1970 timestamp.
   *
   * @param instant the parsed date, may be null
   * @return the date, or null when the exchange sent a sentinel value
   */
  private static Instant nullUnlessEpoch(Instant instant) {
    return instant == null || instant.toEpochMilli() <= 0 ? null : instant;
  }

  public static InstrumentMetaData instrumentToInstrumentMetaData(
      GateioInstrumentDetails gateioInstrumentDetails) {
    InstrumentStatus status =
        mapFuturesStatus(
            gateioInstrumentDetails.getStatus(),
            Boolean.TRUE.equals(gateioInstrumentDetails.getInDelisting()));
    // Delisted and inverse contracts can miss some of the numeric fields; a missing value must not
    // abort the whole metadata load.
    BigDecimal minimumAmount =
        multiplyOrNull(
            gateioInstrumentDetails.getOrderSizeMin(),
            gateioInstrumentDetails.getQuantoMultiplier());
    BigDecimal maximumAmount =
        multiplyOrNull(
            gateioInstrumentDetails.getOrderSizeMax(),
            gateioInstrumentDetails.getQuantoMultiplier());
    return InstrumentMetaData.builder()
        .contractValue(gateioInstrumentDetails.getQuantoMultiplier())
        .tradingFee(gateioInstrumentDetails.getTakerFeeRate())
        .minimumAmount(minimumAmount)
        .maximumAmount(maximumAmount)
        .priceStepSize(gateioInstrumentDetails.getOrderPriceRound())
        // no data, so suggest that equals to order min size
        .amountStepSize(minimumAmount)
        .volumeScale(minimumAmount == null ? null : numberOfDecimals(minimumAmount))
        .priceScale(
            gateioInstrumentDetails.getOrderPriceRound() == null
                ? null
                : numberOfDecimals(gateioInstrumentDetails.getOrderPriceRound()))
        // Gate accepts contract market orders (price=0, tif=ioc); market_order_size_max and
        // market_order_max_stock are zero even for ordinary perpetuals, so they are no flag
        .marketOrderEnabled(true)
        .status(status)
        .listingDate(nullUnlessEpoch(gateioInstrumentDetails.getLaunchTime()))
        .delistingDate(
            nullUnlessEpoch(resolveFuturesDelistingDate(gateioInstrumentDetails, status)))
        .build();
  }

  /**
   * Maps a raw Gate.io futures contract {@code status} to an {@link InstrumentStatus}. A contract
   * that is still {@code trading} but flagged {@code in_delisting} is already being delisted.
   *
   * @param raw the raw status string from the exchange, may be null
   * @param inDelisting whether the exchange flags the contract as in the delisting process
   * @return the mapped status, null when the exchange reports no status, or {@link
   *     InstrumentStatus#UNKNOWN} for a reported but unmapped value
   */
  static InstrumentStatus mapFuturesStatus(String raw, boolean inDelisting) {
    if (raw == null) {
      return null;
    }
    switch (raw) {
      case "prelaunch":
        return InstrumentStatus.PENDING_LISTING;
      case "trading":
        return inDelisting ? InstrumentStatus.DELISTING : InstrumentStatus.TRADING;
      case "delisting":
        return InstrumentStatus.DELISTING;
      case "delisted":
        return InstrumentStatus.DELISTED;
      case "circuit_breaker":
        return InstrumentStatus.HALTED;
      default:
        return InstrumentStatus.UNKNOWN;
    }
  }

  /**
   * Resolves the listing date of a spot pair: {@code sell_start} is filled for pairs that opened on
   * the sell side, while pairs that opened on the buy side only report {@code buy_start}.
   *
   * @param details the raw pair details
   * @return the listing instant, or null when the exchange reports neither
   */
  private static Instant resolveSpotListingDate(GateioCurrencyPairDetails details) {
    Instant sells = nullUnlessEpoch(details.getStartOfSells());
    return sells != null ? sells : nullUnlessEpoch(details.getStartOfBuys());
  }

  /**
   * Resolves the delisting date of a futures contract. Gate reports {@code delisting_time} for
   * contracts approaching or in delisting, but for an already-delisted contract it may be absent,
   * or arrive as the epoch-zero sentinel that means "no date", while {@code delisted_time} is
   * filled; only then does the resolved date fall back to {@code delisted_time}.
   *
   * @param details the raw contract details
   * @param status the already-mapped instrument status
   * @return the delisting instant, or null when the exchange reports none
   */
  private static Instant resolveFuturesDelistingDate(
      GateioInstrumentDetails details, InstrumentStatus status) {
    Instant scheduled = nullUnlessEpoch(details.getDelistingTime());
    if (scheduled == null
        && status == InstrumentStatus.DELISTED
        && nullUnlessEpoch(details.getDelistedTime()) != null) {
      return details.getDelistedTime();
    }
    return scheduled;
  }

  public static String toGateioInstrument(OrderStatus orderStatus) {
    switch (orderStatus) {
      case OPEN:
        return "open";
      case CLOSED:
        return "finished";
      default:
        throw new IllegalArgumentException("Can't map " + orderStatus);
    }
  }

  public static OrderStatus toOrderStatus(GateioSpotOrderResponse gateioSpotOrderResponse) {
    if (gateioSpotOrderResponse.getStatus() == null) {
      return null;
    }
    switch (gateioSpotOrderResponse.getStatus()) {
      case "open":
      case "put":
        return OrderStatus.OPEN;

      case "closed":
        // if more than `PARTIALLY_FILLED_SCALE` left to fill -> set to `PARTIALLY_FILLED`
        if (gateioSpotOrderResponse
                .getAmountLeftToFill()
                .compareTo(gateioSpotOrderResponse.getAmount().multiply(PARTIALLY_FILLED_SCALE))
            > 0) {
          return OrderStatus.PARTIALLY_FILLED;
        } else {
          return OrderStatus.FILLED;
        }
      case "filled":
      case "finish":
        return OrderStatus.FILLED;

      case "cancelled":
      case "stp":
        return OrderStatus.CANCELED;

      default:
        throw new IllegalArgumentException("Can't map " + gateioSpotOrderResponse.getStatus());
    }
  }

  public static OrderStatus toOrderStatusFutures(
      GateioFuturesOrderResponse gateioFuturesOrderResponse) {

    switch (gateioFuturesOrderResponse.getStatus()) {
      case "open":
        return OrderStatus.OPEN;

      case "finished":
        switch (gateioFuturesOrderResponse.getFinishAs()) {
          case "filled":
            return OrderStatus.FILLED;
          case "cancelled":
            return OrderStatus.CANCELED;
        }

      default:
        throw new IllegalArgumentException("Can't map " + gateioFuturesOrderResponse.getStatus());
    }
  }

  public static GateioSpotOrderRequest toGateioSpotOrderRequest(MarketOrder marketOrder) {
    GateioSpotOrderRequest.GateioSpotOrderRequestBuilder builder =
        GateioSpotOrderRequest.builder()
            .currencyPair(marketOrder.getInstrument())
            .side(marketOrder.getType())
            .clientOrderId(formatUserReference(marketOrder.getUserReference()))
            .type("market")
            .timeInForce("ioc")
            .amount(marketOrder.getOriginalAmount().toPlainString());
    return builder.build();
  }

  public static GateioSpotOrderRequest toGateioSpotOrderRequest(LimitOrder limitOrder) {
    GateioSpotOrderRequest.GateioSpotOrderRequestBuilder builder =
        GateioSpotOrderRequest.builder()
            .currencyPair(limitOrder.getInstrument())
            .side(limitOrder.getType())
            .clientOrderId(formatUserReference(limitOrder.getUserReference()))
            .type("limit")
            .timeInForce("gtc")
            .price(limitOrder.getLimitPrice().toPlainString())
            .amount(limitOrder.getOriginalAmount().toPlainString());
    return builder.build();
  }

  public static GateioFuturesOrderRequest toGateioFuturesOrder(
      MarketOrder marketOrder, BigDecimal contractValue) {
    BigDecimal size = convertVolumeToContractSize(marketOrder.getOriginalAmount(), contractValue);
    String userReference = formatUserReference(marketOrder.getUserReference());
    return GateioFuturesOrderRequest.builder()
        .contract(toGateioInstrument(marketOrder.getInstrument()))
        .size(getGateioSize(marketOrder, size))
        .price(
            BigDecimal.ZERO
                .toPlainString()) // a price of 0 with tif as ioc represents a market order.
        .text(userReference)
        .timeInForce("ioc")
        .reduceOnly(isReduceOnly(marketOrder))
        .build();
  }

  public static String getGateioSize(Order order, BigDecimal size) {
    return order.getType() == OrderType.BID | order.getType() == OrderType.EXIT_ASK
        ? size.toPlainString()
        : size.negate().toPlainString();
  }

  private static String formatUserReference(String userReference) {
    String result;
    if (userReference != null)
      if (userReference.startsWith("t-")) result = userReference;
      else result = "t-" + userReference;
    else result = "t-" + System.currentTimeMillis();
    return result;
  }

  public static GateioFuturesOrderRequest toGateioFuturesOrder(
      LimitOrder limitOrder, BigDecimal contractValue) {
    var builder = GateioFuturesOrderRequest.builder();
    if (limitOrder.getOrderFlags() != null) {
      Set<Order.IOrderFlags> flags = limitOrder.getOrderFlags();
      for (var flag : flags)
        if (flag instanceof GateioOrderFlags)
          builder.timeInForce(((GateioOrderFlags) flag).timeInForce.name().toLowerCase(Locale.ROOT));
    }
    BigDecimal size = convertVolumeToContractSize(limitOrder.getOriginalAmount(), contractValue);
    return builder
        .contract(toGateioInstrument(limitOrder.getInstrument()))
        .size(getGateioSize(limitOrder, size))
        .price(limitOrder.getLimitPrice().toPlainString())
        .text(formatUserReference(limitOrder.getUserReference()))
        .reduceOnly(isReduceOnly(limitOrder))
        .build();
  }

  private static boolean isReduceOnly(Order order) {
    return order.getType() == OrderType.EXIT_ASK || order.getType() == OrderType.EXIT_BID;
  }

  public static Order toOrder(
      GateioFuturesOrderResponse gateioFutureOrderResponse, BigDecimal contractValue) {
    Order.Builder builder;
    Instrument instrument = gateioFutureOrderResponse.getContract();
    OrderType orderType =
        gateioFutureOrderResponse.getSize().signum() > 0 ? OrderType.BID : OrderType.ASK;
    BigDecimal amount =
        convertContractSizeToVolume(gateioFutureOrderResponse.getSize().abs(), contractValue);
    //  a price of 0 with tif as ioc represents a market order.
    if (gateioFutureOrderResponse.getPrice().compareTo(BigDecimal.ZERO) == 0
        && gateioFutureOrderResponse.getTimeInForce().equals("ioc"))
      builder = new MarketOrder.Builder(orderType, instrument);
    else
      builder =
          new LimitOrder.Builder(orderType, instrument)
              .limitPrice(gateioFutureOrderResponse.getPrice());
    OrderStatus status = toOrderStatusFutures(gateioFutureOrderResponse);
    Date timestamp;
    if (gateioFutureOrderResponse.getFinishTimeMs() != null)
      timestamp = Date.from(gateioFutureOrderResponse.getFinishTimeMs());
    else if (gateioFutureOrderResponse.getUpdatedTimeMs() != null)
      timestamp = Date.from(gateioFutureOrderResponse.getUpdatedTimeMs());
    else {
      if (gateioFutureOrderResponse.getCreateTimeMs() != null)
        timestamp = Date.from(gateioFutureOrderResponse.getCreateTimeMs());
      else if (gateioFutureOrderResponse.getFinishTime() != null)
        timestamp = Date.from(gateioFutureOrderResponse.getFinishTime());
      else if (gateioFutureOrderResponse.getUpdatedTime() != null)
        timestamp = Date.from(gateioFutureOrderResponse.getUpdatedTime());
      else timestamp = Date.from(gateioFutureOrderResponse.getCreateTime());
    }
    return builder
        .id(String.valueOf(gateioFutureOrderResponse.getId()))
        .userReference(gateioFutureOrderResponse.getText())
        .originalAmount(amount)
        .cumulativeAmount(
            amount.subtract(
                convertContractSizeToVolume(gateioFutureOrderResponse.getLeft(), contractValue)
                    .abs()))
        .orderStatus(status)
        .timestamp(timestamp)
        .averagePrice(gateioFutureOrderResponse.getFillPrice())
        .fee(gateioFutureOrderResponse.getFee())
        .feeCurrency(toFuturesFeeCurrency(instrument))
        .build();
  }

  /**
   * Gate.io does not report {@code fee_currency} for futures orders: the trading fee is always
   * charged in the settlement currency of the contract, which is the counter currency of the
   * contract instrument (USDT for {@code BTC/USDT/PERP}, BTC for BTC-margined contracts such as
   * {@code BTC/BTC/PERP}).
   *
   * <p>Note that the settlement currency is only derived correctly when the contract instrument is
   * declared with the settlement currency as its counter, which is how Gate.io names its contracts
   * (a BTC-margined contract is {@code BTC_BTC} on the wire).
   */
  private static Currency toFuturesFeeCurrency(Instrument instrument) {
    return instrument == null ? null : instrument.getCounter();
  }

  public static Order toOrder(GateioSpotOrderResponse gateioOrder) {
    Order.Builder builder;
    Instrument instrument = gateioOrder.getCurrencyPair();
    OrderType orderType = gateioOrder.getSide();

    builder =
        switch (gateioOrder.getType()) {
          case "market" -> new MarketOrder.Builder(orderType, instrument);
          case "limit" ->
              new LimitOrder.Builder(orderType, instrument).limitPrice(gateioOrder.getPrice());
          default -> throw new IllegalArgumentException("Can't map " + gateioOrder.getType());
        };

    // if filled then calculate amounts
    OrderStatus status = toOrderStatus(gateioOrder);

    // `filled_amount` is the gross filled amount in the base currency exactly as reported by
    // Gate.io. For buy orders Gate.io charges the fee in the base currency of the pair and reports
    // it separately in `fee`/`fee_currency`, so the fee is intentionally not deducted from
    // `cumulativeAmount`.
    if (status == OrderStatus.FILLED || status == OrderStatus.PARTIALLY_FILLED) {
      if (orderType == OrderType.BID) {
        builder.cumulativeAmount(gateioOrder.getFilledAmount());
        if ("market".equals(gateioOrder.getType())) {
          // It is better not to pass anything than a calculated value that is incorrect.
          builder.originalAmount(null);
        } else builder.originalAmount(gateioOrder.getAmount());
      } else if (orderType == OrderType.ASK) {
        builder
            .cumulativeAmount(gateioOrder.getFilledAmount())
            .originalAmount(gateioOrder.getAmount());
      } else {
        throw new IllegalArgumentException("Can't map " + orderType);
      }
    } else {
      builder.cumulativeAmount(BigDecimal.ZERO).originalAmount(gateioOrder.getAmount());
    }

    boolean paidInGateToken = isFeePaidInGateToken(gateioOrder.getFee(), gateioOrder.getGtFee());

    return builder
        .id(gateioOrder.getId())
        .userReference(gateioOrder.getClientOrderId())
        .timestamp(Date.from(gateioOrder.getCreatedAt()))
        .orderStatus(status)
        .averagePrice(gateioOrder.getAvgDealPrice())
        .fee(paidInGateToken ? gateioOrder.getGtFee() : gateioOrder.getFee())
        .feeCurrency(paidInGateToken ? Currency.GT : gateioOrder.getFeeCurrency())
        .build();
  }

  /**
   * When the account has GateToken fee deduction (GT discount) enabled, Gate.io reports {@code fee}
   * as zero in the traded currency and places the fee actually charged into {@code gt_fee},
   * denominated in GateToken. The two fields are mutually exclusive: exactly one of them carries
   * the charged fee.
   *
   * @param fee the {@code fee} field of the exchange response
   * @param gtFee the {@code gt_fee} field of the exchange response
   * @return true when the fee was charged in GateToken and {@code gt_fee} should be used
   */
  public static boolean isFeePaidInGateToken(BigDecimal fee, BigDecimal gtFee) {
    return (fee == null || fee.signum() == 0) && gtFee != null && gtFee.signum() != 0;
  }

  public static UserTrade toUserTrade(GateioUserTradeRaw gateioUserTradeRaw) {
    boolean paidInGateToken =
        isFeePaidInGateToken(gateioUserTradeRaw.getFee(), gateioUserTradeRaw.getGtFee());
    return GateioUserTrade.builder()
        .type(gateioUserTradeRaw.getSide())
        .originalAmount(gateioUserTradeRaw.getAmount())
        .instrument(gateioUserTradeRaw.getCurrencyPair())
        .price(gateioUserTradeRaw.getPrice())
        .timestamp(Date.from(gateioUserTradeRaw.getTimeMs()))
        .id(String.valueOf(gateioUserTradeRaw.getId()))
        .orderId(String.valueOf(gateioUserTradeRaw.getOrderId()))
        .feeAmount(paidInGateToken ? gateioUserTradeRaw.getGtFee() : gateioUserTradeRaw.getFee())
        .feeCurrency(paidInGateToken ? Currency.GT : gateioUserTradeRaw.getFeeCurrency())
        .orderUserReference(gateioUserTradeRaw.getRemark())
        .role(gateioUserTradeRaw.getRole())
        .build();
  }

  public static GateioWithdrawalRequest toGateioWithdrawalRequest(GateioWithdrawFundsParams p) {
    return GateioWithdrawalRequest.builder()
        .clientRecordId(p.getClientRecordId())
        .address(p.getAddress())
        .tag(p.getAddressTag())
        .chain(p.getChain())
        .amount(p.getAmount())
        .currency(p.getCurrency())
        .build();
  }

  public static Ticker toTickerSpot(GateioTicker gateioTicker) {
    return new Ticker.Builder()
        .instrument(fromGateioInstrument(gateioTicker.getCurrencyPair(), false))
        .last(gateioTicker.getLastPrice())
        .bid(gateioTicker.getHighestBid())
        .bidSize(gateioTicker.getHighestBidSize())
        .ask(gateioTicker.getLowestAsk())
        .askSize(gateioTicker.getLowestAskSize())
        .high(gateioTicker.getMaxPrice24h())
        .low(gateioTicker.getMinPrice24h())
        .volume(gateioTicker.getAssetVolume())
        .quoteVolume(gateioTicker.getQuoteVolume())
        .percentageChange(gateioTicker.getChangePercentage24h())
        .build();
  }

  public static Ticker toTickerFutures(
      GateioFuturesTickerAndFunding gateioTicker, BigDecimal contractValue) {
    return new Ticker.Builder()
        .instrument(gateioTicker.getContract())
        .last(gateioTicker.getLastPrice())
        .bid(gateioTicker.getHighestBid())
        .bidSize(gateioTicker.getHighestBidSize())
        .ask(gateioTicker.getLowestAsk())
        .askSize(gateioTicker.getLowestAskSize())
        .high(gateioTicker.getHigh24h())
        .low(gateioTicker.getLow24h())
        .volume(convertContractSizeToVolume(gateioTicker.getVolume24h(), contractValue))
        .quoteVolume(gateioTicker.getVolume24hQuote())
        .percentageChange(gateioTicker.getChangePercentage24h())
        .build();
  }

  public static CandleStickData toCandleStickDataSpot(
      List<GateioSpotCandlestick> gateioSpotCandlesticks, Instrument instrument) {
    List<CandleStick> candleSticks =
        gateioSpotCandlesticks.stream()
            .map(
                gateioSpotCandlestick ->
                    new CandleStick.Builder()
                        .timestamp(Instant.ofEpochSecond(gateioSpotCandlestick.getTimestamp()))
                        .open(gateioSpotCandlestick.getOpen())
                        .high(gateioSpotCandlestick.getHigh())
                        .low(gateioSpotCandlestick.getLow())
                        .close(gateioSpotCandlestick.getClose())
                        .volume(gateioSpotCandlestick.getVolume())
                        .quotaVolume(gateioSpotCandlestick.getQuoteVolume())
                        .completed(gateioSpotCandlestick.isCompleted())
                        .build())
            .collect(Collectors.toList());

    return new CandleStickData(instrument, candleSticks);
  }

  public static CandleStickData toCandleStickDataFutures(
      List<GateioFuturesCandlestick> gateioFuturesCandlesticks,
      Instrument instrument,
      BigDecimal contractValue) {
    List<CandleStick> candleSticks =
        gateioFuturesCandlesticks.stream()
            .map(
                gateioFuturesCandlestick ->
                    new CandleStick.Builder()
                        .timestamp(Instant.ofEpochSecond(gateioFuturesCandlestick.getTimestamp()))
                        .open(gateioFuturesCandlestick.getOpen())
                        .high(gateioFuturesCandlestick.getHigh())
                        .low(gateioFuturesCandlestick.getLow())
                        .close(gateioFuturesCandlestick.getClose())
                        .volume(
                            convertContractSizeToVolume(
                                gateioFuturesCandlestick.getVolume(), contractValue))
                        .quotaVolume(gateioFuturesCandlestick.getQuoteVolume())
                        .build())
            .collect(Collectors.toList());

    return new CandleStickData(instrument, candleSticks);
  }

  public static FundingRecord toFundingRecords(GateioAccountBookRecord gateioAccountBookRecord) {
    return FundingRecord.builder()
        .internalId(gateioAccountBookRecord.getId())
        .date(Date.from(gateioAccountBookRecord.getTimestamp()))
        .currency(gateioAccountBookRecord.getCurrency())
        .balance(gateioAccountBookRecord.getBalance())
        .type(gateioAccountBookRecord.getType())
        .amount(gateioAccountBookRecord.getChange().abs())
        .description(gateioAccountBookRecord.getTypeDescription())
        .build();
  }

  private static int numberOfDecimals(BigDecimal value) {
    double d = value.doubleValue();
    return -(int) Math.round(Math.log10(d));
  }

  /**
   * Maps a futures position to {@link OpenPosition}. The side comes from {@code mode} in dual
   * (hedge) mode — {@code dual_long} / {@code dual_short} — because the size sign is not reliable
   * there (it can be unsigned or zero when a side closes); in single mode the sign of {@code size}
   * decides. {@code size} is reported in contracts and converted to the base currency amount.
   */
  public static OpenPosition toOpenPosition(
      GateioFuturesPositionResponse position, BigDecimal contractValue) {
    BigDecimal size = position.getSize() == null ? BigDecimal.ZERO : position.getSize();
    BigDecimal volume =
        contractValue == null ? size.abs() : convertContractSizeToVolume(size.abs(), contractValue);
    return OpenPosition.builder()
        .id(position.getId() != null ? String.valueOf(position.getId()) : null)
        .instrument(position.getContract())
        .type(toOpenPositionType(position.getMode(), size))
        .marginMode(toMarginMode(position.getPosMarginMode(), position.getLeverage()))
        .size(volume)
        .price(position.getEntryPrice())
        .liquidationPrice(
            position.getLiqPrice() != null
                ? position.getLiqPrice()
                : position.getLiquidationPrice())
        .unRealisedPnl(position.getUnrealisedPnl())
        .createdAt(position.getOpenTime())
        .updatedAt(position.getUpdateTime())
        .build();
  }

  /**
   * Resolves the position side. Dual-mode values win over the size sign; anything else (including
   * {@code single} and future modes) falls back to the signed size. Note that a zero size in single
   * mode (a closing update) carries no side information and resolves to {@code LONG} — the side of
   * a closed single-mode position cannot be recovered from the payload itself.
   */
  public static OpenPosition.Type toOpenPositionType(String mode, BigDecimal size) {
    if ("dual_short".equals(mode)) {
      return OpenPosition.Type.SHORT;
    }
    if ("dual_long".equals(mode)) {
      return OpenPosition.Type.LONG;
    }
    return size != null && size.signum() < 0 ? OpenPosition.Type.SHORT : OpenPosition.Type.LONG;
  }

  /**
   * Resolves the margin mode: {@code pos_margin_mode} when present, otherwise the legacy leverage
   * rule (0 means cross margin, a positive leverage means isolated margin).
   */
  public static OpenPosition.MarginMode toMarginMode(String posMarginMode, BigDecimal leverage) {
    if (posMarginMode != null) {
      if ("isolated".equalsIgnoreCase(posMarginMode)) {
        return OpenPosition.MarginMode.ISOLATED;
      }
      if ("cross".equalsIgnoreCase(posMarginMode)) {
        return OpenPosition.MarginMode.CROSS;
      }
    }
    if (leverage != null) {
      return leverage.signum() > 0
          ? OpenPosition.MarginMode.ISOLATED
          : OpenPosition.MarginMode.CROSS;
    }
    return null;
  }

  public static BigDecimal convertContractSizeToVolume(BigDecimal size, BigDecimal contractValue) {
    return size.multiply(contractValue).stripTrailingZeros();
  }

  public static BigDecimal convertVolumeToContractSize(BigDecimal size, BigDecimal contractValue) {
    return size.divide(contractValue, 20, RoundingMode.HALF_DOWN).stripTrailingZeros();
  }

  // only need for fully close position in two way mode, not realized yet
  public static String getPositionSide(Order.OrderType orderType, OrderHedgeMode hedgeMode) {
    String positionSide = null;
    if (hedgeMode.equals(TWOWAY)) {
      switch (orderType) {
        case EXIT_ASK:
          {
            positionSide = "close_short";
            break;
          }
        case EXIT_BID:
          {
            positionSide = "close_long";
            break;
          }
      }
    }
    return positionSide;
  }
}
