package org.knowm.xchange.binance;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.apache.commons.lang3.ObjectUtils;
import org.knowm.xchange.binance.dto.account.AssetDetail;
import org.knowm.xchange.binance.dto.account.BinanceAccountInformation;
import org.knowm.xchange.binance.dto.account.futures.BinanceFutureAccountInformation;
import org.knowm.xchange.binance.dto.account.futures.BinancePosition;
import org.knowm.xchange.binance.dto.marketdata.BinanceAggTrades;
import org.knowm.xchange.binance.dto.marketdata.BinanceFundingRate;
import org.knowm.xchange.binance.dto.marketdata.BinanceKline;
import org.knowm.xchange.binance.dto.marketdata.BinanceTicker24h;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.BinanceExchangeInfo;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.Filter;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.Symbol;
import org.knowm.xchange.binance.dto.trade.BinanceOrder;
import org.knowm.xchange.binance.dto.trade.BinanceTrade;
import org.knowm.xchange.binance.dto.trade.OrderSide;
import org.knowm.xchange.binance.dto.trade.OrderStatus;
import org.knowm.xchange.binance.service.BinanceTradeService.BinanceOrderFlags;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.derivative.OptionsContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.IOrderFlags;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.account.Wallet;
import org.knowm.xchange.dto.marketdata.*;
import org.knowm.xchange.dto.meta.CurrencyMetaData;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.dto.meta.OrderRestriction;
import org.knowm.xchange.dto.meta.WalletHealth;
import org.knowm.xchange.dto.trade.*;
import org.knowm.xchange.instrument.Instrument;

public class BinanceAdapters {
  private static final DateTimeFormatter DATE_TIME_FMT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private static final Map<String, CurrencyPair> SYMBOL_TO_CURRENCY_PAIR = new HashMap<>();

  /**
   * Binance returns this delivery date (2100-01-01T00:00:00Z) for contracts that have no delivery
   * date, e.g. perpetual futures.
   */
  private static final long NO_DELIVERY_DATE_SENTINEL = 4133404800000L;

  /**
   * Contract types the futures metadata adapter skips for now: dated contracts (quarters) share the
   * same {@link FuturesContract} key as their perpetual and need a prompt derived from the delivery
   * date; TradFi perpetual contracts need their own instrument shape.
   */
  private static final Set<String> EXCLUDED_CONTRACT_TYPES =
      Set.of("TRADIFI_PERPETUAL", "CURRENT_QUARTER", "NEXT_QUARTER");

  private BinanceAdapters() {}

  /**
   * Converts a datetime as string in time zone UTC to a Date object
   *
   * @param dateTime String that represents datetime in zone UTC
   * @return Date Object in time zone UTC
   */
  public static Date toDate(String dateTime) {
    return java.util.Date.from(Instant.from(toLocalDateTime(dateTime).atZone(ZoneId.of("UTC"))));
  }

  public static LocalDateTime toLocalDateTime(String dateTime) {
    return LocalDateTime.parse(dateTime, DATE_TIME_FMT);
  }

  public static String toSymbol(Instrument pair) {

    return toSymbol(pair, false);
  }

  public static String toInverseSymbol(Instrument pair) {

    return toSymbol(pair, true);
  }

  public static Boolean isInverse(Instrument pair) {
    if (pair instanceof FuturesContract && pair.getCounter().equals(Currency.USD)) {
      return true;
    } else {
      return false;
    }
  }

  public static String toSymbol(Instrument pair, Boolean isInverse) {
    String symbol;

    if (pair.equals(CurrencyPair.IOTA_BTC)) {
      symbol = "IOTABTC";
    } else if (pair instanceof FuturesContract) {
      if (isInverse) {
        FuturesContract contract = (FuturesContract) pair;
        symbol = contract.getCurrencyPair().toString().replace("/", "");
        symbol = symbol + "_" + contract.getPrompt();
      } else {
        symbol = ((FuturesContract) pair).getCurrencyPair().toString().replace("/", "");
      }
    } else if (pair instanceof OptionsContract) {
      symbol = ((OptionsContract) pair).getCurrencyPair().toString().replace("/", "");
    } else {
      symbol =
          ((CurrencyPair) pair).getBase().getCurrencyCode()
              + ((CurrencyPair) pair).getCounter().getCurrencyCode();
    }
    return symbol;
  }

  public static String toSymbol(Currency currency) {
    if (Currency.IOT.equals(currency)) {
      return "IOTA";
    }
    return currency.getSymbol();
  }

  public static OrderType convert(OrderSide side) {
    switch (side) {
      case BUY:
        return OrderType.BID;
      case SELL:
        return OrderType.ASK;
      default:
        throw new RuntimeException("Not supported order side: " + side);
    }
  }

  public static OrderSide convert(OrderType type) {
    switch (type) {
      case ASK:
      case EXIT_BID:
        return OrderSide.SELL;
      case BID:
      case EXIT_ASK:
        return OrderSide.BUY;
      default:
        throw new RuntimeException("Not supported order type: " + type);
    }
  }

  // orderId can be null in some cases
  public static Long id(String id) {
    if (id == null || id.isEmpty()) {
      return null;
    }
    try {
      return Long.parseLong(id);
    } catch (Throwable e) {
      throw new IllegalArgumentException("Binance id must be a valid long number.", e);
    }
  }

  public static Order.OrderStatus adaptOrderStatus(OrderStatus orderStatus) {
    switch (orderStatus) {
      case NEW:
        return Order.OrderStatus.NEW;
      case FILLED:
        return Order.OrderStatus.FILLED;
      case EXPIRED:
        return Order.OrderStatus.EXPIRED;
      case CANCELED:
        return Order.OrderStatus.CANCELED;
      case REJECTED:
        return Order.OrderStatus.REJECTED;
      case PENDING_CANCEL:
        return Order.OrderStatus.PENDING_CANCEL;
      case PARTIALLY_FILLED:
        return Order.OrderStatus.PARTIALLY_FILLED;
      default:
        return Order.OrderStatus.UNKNOWN;
    }
  }

  public static OrderType convertType(boolean isBuyer) {
    return isBuyer ? OrderType.BID : OrderType.ASK;
  }

  /**
   * Maps the {@code m} ("is the buyer the maker?") flag of Binance public trades to the side of the
   * taker (aggressor): if the buyer was the maker, the taker sold ({@link OrderType#ASK}),
   * otherwise the taker bought ({@link OrderType#BID}).
   */
  public static OrderType convertTakerSide(boolean isBuyerMaker) {
    return isBuyerMaker ? OrderType.ASK : OrderType.BID;
  }

  public static void putSymbolMapping(String symbol, CurrencyPair currencyPair) {
    SYMBOL_TO_CURRENCY_PAIR.put(symbol, currencyPair);
  }

  public static CurrencyPair toCurrencyPair(String symbol) {
    return SYMBOL_TO_CURRENCY_PAIR.get(symbol);
  }

  public static Instrument adaptSymbol(String symbol, boolean isFuture) {
    if (symbol.endsWith("_PERP")) {
      // COIN-Margin instrument
      String pair = symbol.substring(0, symbol.indexOf("_"));
      return new FuturesContract(pair.substring(0, pair.indexOf("USD")) + "/USD/PERP");
    }
    CurrencyPair currencyPair = toCurrencyPair(symbol);
    return (isFuture) ? new FuturesContract(currencyPair, "PERP") : currencyPair;
  }

  public static OpenOrders adaptOpenOrders(List<BinanceOrder> binanceOrders, boolean isFuture) {
    List<LimitOrder> limitOrders = new ArrayList<>();
    List<Order> otherOrders = new ArrayList<>();
    binanceOrders.forEach(
        binanceOrder -> {
          Order order = BinanceAdapters.adaptOrder(binanceOrder, isFuture);
          if (order instanceof LimitOrder) {
            limitOrders.add((LimitOrder) order);
          } else {
            otherOrders.add(order);
          }
        });

    return new OpenOrders(limitOrders, otherOrders);
  }

  public static Order adaptOrder(BinanceOrder order, boolean isFuture) {
    OrderType type = convert(order.side);
    Instrument instrument = adaptSymbol(order.symbol, isFuture);
    Order.Builder builder;
    if (order.type.equals(org.knowm.xchange.binance.dto.trade.OrderType.MARKET)) {
      builder = new MarketOrder.Builder(type, instrument);
    } else if (order.type.equals(org.knowm.xchange.binance.dto.trade.OrderType.LIMIT)
        || order.type.equals(org.knowm.xchange.binance.dto.trade.OrderType.LIMIT_MAKER)) {
      builder = new LimitOrder.Builder(type, instrument).limitPrice(order.price);
    } else {
      builder = new StopOrder.Builder(type, instrument).stopPrice(order.stopPrice);
    }
    builder
        .orderStatus(adaptOrderStatus(order.status))
        .originalAmount(order.origQty)
        .id(Long.toString(order.orderId))
        .timestamp(order.getTime())
        .cumulativeAmount(order.executedQty);

    if (order.executedQty != null
        && order.cumulativeQuoteQty != null
        && order.executedQty.signum() != 0
        && order.cumulativeQuoteQty.signum() != 0) {
      builder.averagePrice(
          order.cumulativeQuoteQty.divide(order.executedQty, MathContext.DECIMAL32));
    } else if (order.averagePrice != null && order.averagePrice.compareTo(BigDecimal.ZERO) != 0) {
      builder.averagePrice(order.averagePrice);
    }
    if (order.clientOrderId != null) {
      builder.userReference(order.clientOrderId);
      builder.flag(BinanceOrderFlags.withClientId(order.clientOrderId));
    }
    return builder.build();
  }

  /**
   * Resolves the instrument from the ticker symbol through the symbol mapping. If not mapped,
   * returns null for spot and a ticker with a null currency pair for futures.
   */
  public static Ticker toTicker(BinanceTicker24h binanceTicker24h, boolean isFuture) {
    Instrument instrument = adaptSymbol(binanceTicker24h.getSymbol(), isFuture);

    if (instrument == null) {
      return null;
    }

    return toTicker(binanceTicker24h, instrument);
  }

  /**
   * Uses the given instrument instead of resolving the symbol through the symbol mapping. The
   * instrument must correspond to the ticker symbol; this is not validated.
   */
  public static Ticker toTicker(BinanceTicker24h binanceTicker24h, Instrument instrument) {
    return new Ticker.Builder()
        .instrument(instrument)
        .open(binanceTicker24h.getOpenPrice())
        .ask(binanceTicker24h.getAskPrice())
        .bid(binanceTicker24h.getBidPrice())
        .last(binanceTicker24h.getLastPrice())
        .high(binanceTicker24h.getHighPrice())
        .low(binanceTicker24h.getLowPrice())
        .volume(binanceTicker24h.getVolume())
        .vwap(binanceTicker24h.getWeightedAvgPrice())
        .askSize(binanceTicker24h.getAskQty())
        .bidSize(binanceTicker24h.getBidQty())
        .quoteVolume(binanceTicker24h.getQuoteVolume())
        .timestamp(
            binanceTicker24h.getCloseTime() > 0 ? new Date(binanceTicker24h.getCloseTime()) : null)
        .percentageChange(binanceTicker24h.getPriceChangePercent())
        .build();
  }

  static CurrencyMetaData adaptCurrencyMetaData(
      Map<Currency, CurrencyMetaData> currencies,
      Currency currency,
      Map<String, AssetDetail> assetDetailMap,
      int precision) {
    if (assetDetailMap != null) {
      AssetDetail asset = assetDetailMap.get(currency.getCurrencyCode());
      if (asset != null) {
        BigDecimal withdrawalFee = asset.getWithdrawFee().stripTrailingZeros();
        BigDecimal minWithdrawalAmount =
            new BigDecimal(asset.getMinWithdrawAmount()).stripTrailingZeros();
        WalletHealth walletHealth =
            getWalletHealth(asset.isDepositStatus(), asset.isWithdrawStatus());
        return new CurrencyMetaData(precision, withdrawalFee, minWithdrawalAmount, walletHealth);
      }
    }

    BigDecimal withdrawalFee = null;
    BigDecimal minWithdrawalAmount = null;
    if (currencies.containsKey(currency)) {
      CurrencyMetaData currencyMetaData = currencies.get(currency);
      withdrawalFee = currencyMetaData.getWithdrawalFee();
      minWithdrawalAmount = currencyMetaData.getMinWithdrawalAmount();
    }
    return new CurrencyMetaData(precision, withdrawalFee, minWithdrawalAmount);
  }

  private static WalletHealth getWalletHealth(boolean depositEnabled, boolean withdrawEnabled) {
    if (depositEnabled && withdrawEnabled) {
      return WalletHealth.ONLINE;
    }
    if (!depositEnabled && withdrawEnabled) {
      return WalletHealth.DEPOSITS_DISABLED;
    }
    if (depositEnabled) {
      return WalletHealth.WITHDRAWALS_DISABLED;
    }
    return WalletHealth.OFFLINE;
  }

  public static org.knowm.xchange.binance.dto.trade.OrderType adaptOrderType(StopOrder order) {

    if (order.getIntention() == null) {
      throw new IllegalArgumentException("Missing intention");
    }

    switch (order.getIntention()) {
      case STOP_LOSS:
        return order.getLimitPrice() == null
            ? (order.getInstrument() instanceof CurrencyPair)
                ? org.knowm.xchange.binance.dto.trade.OrderType.STOP_LOSS
                : org.knowm.xchange.binance.dto.trade.OrderType.STOP_MARKET
            : (order.getInstrument() instanceof CurrencyPair)
                ? org.knowm.xchange.binance.dto.trade.OrderType.STOP_LOSS_LIMIT
                : org.knowm.xchange.binance.dto.trade.OrderType.STOP;
      case TAKE_PROFIT:
        return order.getLimitPrice() == null
            ? (order.getInstrument() instanceof CurrencyPair)
                ? org.knowm.xchange.binance.dto.trade.OrderType.TAKE_PROFIT
                : org.knowm.xchange.binance.dto.trade.OrderType.TAKE_PROFIT_MARKET
            : (order.getInstrument() instanceof CurrencyPair)
                ? org.knowm.xchange.binance.dto.trade.OrderType.TAKE_PROFIT_LIMIT
                : org.knowm.xchange.binance.dto.trade.OrderType.TAKE_PROFIT;
      default:
        throw new IllegalStateException("Unexpected value: " + order.getIntention());
    }
  }

  public static Wallet adaptBinanceFutureWallet(
      BinanceFutureAccountInformation futureAccountInformation) {
    BigDecimal totalPositionsInUsd = BigDecimal.ZERO;

    for (BinancePosition position : futureAccountInformation.getPositions()) {
      if (position.getPositionAmt().abs().compareTo(BigDecimal.ZERO) > 0) {
        totalPositionsInUsd =
            totalPositionsInUsd.add(
                position.getPositionAmt().abs().multiply(position.getEntryPrice()));
      }
    }

    return new Wallet.Builder()
        .balances(
            Collections.singletonList(
                new Balance.Builder()
                    .currency(Currency.USD)
                    .total(futureAccountInformation.getTotalWalletBalance())
                    .build()))
        .id("futures")
        .currentLeverage(
            (totalPositionsInUsd.compareTo(BigDecimal.ZERO) != 0)
                ? totalPositionsInUsd.divide(
                    futureAccountInformation.getTotalWalletBalance(), MathContext.DECIMAL32)
                : BigDecimal.ZERO)
        .features(Collections.singleton(Wallet.WalletFeature.FUTURES_TRADING))
        .build();
  }

  public static Wallet adaptBinanceSpotWallet(BinanceAccountInformation binanceAccountInformation) {

    List<Balance> balances =
        binanceAccountInformation.balances.stream()
            .map(b -> new Balance(b.getCurrency(), b.getTotal(), b.getAvailable()))
            .collect(Collectors.toList());

    return new Wallet.Builder()
        .balances(balances)
        .id("spot")
        .features(EnumSet.of(Wallet.WalletFeature.TRADING))
        .build();
  }

  public static List<OpenPosition> adaptOpenPositions(List<BinancePosition> binancePositions) {
    List<OpenPosition> openPositions = new ArrayList<>();

    for (BinancePosition position : binancePositions) {
      if (position.getPositionAmt().abs().compareTo(BigDecimal.ZERO) > 0) {
        openPositions.add(
            OpenPosition.builder()
                .size(position.getPositionAmt().abs())
                .type(
                    (position.getPositionAmt().compareTo(BigDecimal.ZERO) > 0)
                        ? OpenPosition.Type.LONG
                        : OpenPosition.Type.SHORT)
                .unRealisedPnl(position.getUnrealizedProfit())
                .price(position.getEntryPrice())
                .instrument(adaptSymbol(position.getSymbol(), true))
                .build());
      }
    }

    return openPositions;
  }

  public static UserTrades adaptUserTrades(List<BinanceTrade> binanceTrades, boolean isFuture) {
    List<UserTrade> trades =
        binanceTrades.stream()
            .map(
                t ->
                    UserTrade.builder()
                        .type(BinanceAdapters.convertType(t.isBuyer))
                        .originalAmount(t.qty)
                        .instrument(adaptSymbol(t.symbol, isFuture))
                        .price(t.price)
                        .timestamp(t.getTime())
                        .id(Long.toString(t.id))
                        .orderId(Long.toString(t.orderId))
                        .feeAmount(t.commission)
                        .feeCurrency(
                            t.commissionAsset != null && !t.commissionAsset.isEmpty()
                                ? Currency.getInstance(t.commissionAsset)
                                : null)
                        .build())
            .collect(Collectors.toList());
    long lastId = binanceTrades.stream().map(t -> t.id).max(Long::compareTo).orElse(0L);
    return new UserTrades(trades, lastId, Trades.TradeSortType.SortByTimestamp);
  }

  public static Trades adaptTrades(List<BinanceAggTrades> aggTrades, Instrument instrument) {
    List<Trade> trades =
        aggTrades.stream()
            .map(
                at ->
                    Trade.builder()
                        .type(BinanceAdapters.convertTakerSide(at.buyerMaker))
                        .originalAmount(at.quantity)
                        .instrument(instrument)
                        .price(at.price)
                        .timestamp(at.getTimestamp())
                        .id(Long.toString(at.aggregateTradeId))
                        .build())
            .collect(Collectors.toList());
    return new Trades(trades, Trades.TradeSortType.SortByTimestamp);
  }

  /**
   * @param klines
   * @param currencyPair
   * @return
   */
  public static CandleStickData adaptBinanceCandleStickData(
      List<BinanceKline> klines, CurrencyPair currencyPair) {

    CandleStickData candleStickData = null;
    if (klines.size() != 0) {
      List<CandleStick> candleSticks = new ArrayList<>();
      for (BinanceKline chartData : klines) {
        candleSticks.add(
            new CandleStick.Builder()
                .timestamp(Instant.ofEpochMilli(chartData.getCloseTime()))
                .open(chartData.getOpen())
                .high(chartData.getHigh())
                .low(chartData.getLow())
                .close(chartData.getClose())
                .volume(chartData.getVolume())
                .quotaVolume(chartData.getQuoteAssetVolume())
                .build());
      }
      candleStickData = new CandleStickData(currencyPair, candleSticks);
    }

    return candleStickData;
  }

  public static void adaptFutureExchangeMetaData(
      ExchangeMetaData exchangeMetaData, BinanceExchangeInfo binanceExchangeInfo) {
    List<Symbol> futureSymbols = binanceExchangeInfo.getSymbols();

    for (Symbol futureSymbol : futureSymbols) {
      String contractType = futureSymbol.getContractType();
      if (contractType != null && EXCLUDED_CONTRACT_TYPES.contains(contractType)) {
        continue;
      }
      if (!ObjectUtils.allNotNull(
          futureSymbol.getBaseAsset(),
          futureSymbol.getQuoteAsset(),
          futureSymbol.getFilters(),
          futureSymbol.getOrderTypes())) {
        continue;
      }

      // Every listed contract is exposed whatever its status, only the excluded contract types
      // above and incomplete symbol entries are skipped
      int pairPrecision = 8;
      int amountPrecision = 8;

      BigDecimal minQty = null;
      BigDecimal maxQty = null;
      BigDecimal stepSize = null;

      BigDecimal priceStepSize = null;

      BigDecimal counterMinQty = null;
      BigDecimal counterMaxQty = null;
      BigDecimal counterMaxQtyFallback = null;

      Instrument currentCurrencyPair =
          new FuturesContract(
              new CurrencyPair(futureSymbol.getBaseAsset() + "/" + futureSymbol.getQuoteAsset()),
              "PERP");

      for (Filter filter : futureSymbol.getFilters()) {
        switch (filter.getFilterType()) {
          case "PRICE_FILTER":
            priceStepSize = new BigDecimal(filter.getTickSize()).stripTrailingZeros();
            pairPrecision = Math.min(pairPrecision, numberOfDecimals(filter.getTickSize()));
            // why was here maxPrice as maxQty? used as fallback, but...
            counterMaxQtyFallback = new BigDecimal(filter.getMaxPrice()).stripTrailingZeros();
            break;
          case "LOT_SIZE":
            amountPrecision = Math.min(amountPrecision, numberOfDecimals(filter.getStepSize()));
            minQty = new BigDecimal(filter.getMinQty()).stripTrailingZeros();
            maxQty = new BigDecimal(filter.getMaxQty()).stripTrailingZeros();
            stepSize = new BigDecimal(filter.getStepSize()).stripTrailingZeros();
            break;
          // FUTURES
          case "MIN_NOTIONAL":
            counterMinQty =
                (filter.getNotional() != null)
                    ? new BigDecimal(filter.getNotional()).stripTrailingZeros()
                    : null;
            break;
          // SPOT
          case "NOTIONAL":
            counterMinQty =
                (filter.getMinNotional() != null)
                    ? new BigDecimal(filter.getMinNotional()).stripTrailingZeros()
                    : null;
            counterMaxQty =
                (filter.getMaxNotional() != null)
                    ? new BigDecimal(filter.getMaxNotional()).stripTrailingZeros()
                    : null;
            break;
        }
      }

      if (counterMaxQty == null) {
        counterMaxQty = counterMaxQtyFallback;
      }

      InstrumentStatus status = mapBinanceStatus(futureSymbol.getStatus());
      Instant listingDate =
          futureSymbol.getOnboardDate() != null && futureSymbol.getOnboardDate() > 0
              ? Instant.ofEpochMilli(futureSymbol.getOnboardDate())
              : null;
      Instant delistingDate = null;
      Instant expirationDate = null;
      Long deliveryDate = futureSymbol.getDeliveryDate();
      if (deliveryDate != null && deliveryDate > 0 && deliveryDate != NO_DELIVERY_DATE_SENTINEL) {
        if (status == InstrumentStatus.DELISTING || status == InstrumentStatus.DELISTED) {
          // A closed contract's delivery date is the moment it stopped trading
          delistingDate = Instant.ofEpochMilli(deliveryDate);
        } else {
          expirationDate = Instant.ofEpochMilli(deliveryDate);
        }
      }

      exchangeMetaData
          .getInstruments()
          .put(
              currentCurrencyPair,
              InstrumentMetaData.builder()
                  .minimumAmount(minQty)
                  .maximumAmount(maxQty)
                  .counterMinimumAmount(counterMinQty)
                  .counterMaximumAmount(counterMaxQty)
                  .volumeScale(amountPrecision)
                  .priceScale(pairPrecision)
                  .priceStepSize(priceStepSize)
                  .amountStepSize(stepSize)
                  .marketOrderEnabled(
                      Arrays.asList(futureSymbol.getOrderTypes()).contains("MARKET"))
                  .status(status)
                  .statusRaw(futureSymbol.getStatus())
                  .orderRestriction(mapBinanceRestriction(futureSymbol.getStatus()))
                  .listingDate(listingDate)
                  .delistingDate(delistingDate)
                  .expirationDate(expirationDate)
                  .specialTreatment(false)
                  .build());
    }
  }

  public static ExchangeMetaData adaptExchangeMetaData(
      BinanceExchangeInfo binanceExchangeInfo, Map<String, AssetDetail> assetDetailMap) {
    // populate currency pair keys only, exchange does not provide any other metadata for download
    Map<Instrument, InstrumentMetaData> instruments = new HashMap<>();
    Map<Currency, CurrencyMetaData> currencies = new HashMap<>();

    List<Symbol> symbols = binanceExchangeInfo.getSymbols();

    for (Symbol symbol : symbols) {
      if (!ObjectUtils.allNotNull(
          symbol.getBaseAsset(),
          symbol.getQuoteAsset(),
          symbol.getBaseAssetPrecision(),
          symbol.getQuotePrecision(),
          symbol.getFilters(),
          symbol.getOrderTypes())) {
        continue;
      }

      // Every listed symbol is exposed, whatever its status: consumers decide what they may trade
      // through InstrumentMetaData.status, statusRaw, orderRestriction and isTradable()
      CurrencyPair currentCurrencyPair =
          new CurrencyPair(symbol.getBaseAsset(), symbol.getQuoteAsset());
      instruments.put(currentCurrencyPair, toSpotInstrumentMetaData(symbol));

      int basePrecision = Integer.parseInt(symbol.getBaseAssetPrecision());
      int counterPrecision = Integer.parseInt(symbol.getQuotePrecision());
      Currency baseCurrency = currentCurrencyPair.getBase();
      CurrencyMetaData baseCurrencyMetaData =
          BinanceAdapters.adaptCurrencyMetaData(
              currencies, baseCurrency, assetDetailMap, basePrecision);
      currencies.put(baseCurrency, baseCurrencyMetaData);

      Currency counterCurrency = currentCurrencyPair.getCounter();
      CurrencyMetaData counterCurrencyMetaData =
          BinanceAdapters.adaptCurrencyMetaData(
              currencies, counterCurrency, assetDetailMap, counterPrecision);
      currencies.put(counterCurrency, counterCurrencyMetaData);
    }

    return new ExchangeMetaData(instruments, currencies, null, null, true);
  }

  /**
   * Builds the {@link InstrumentMetaData} for one spot symbol from its filters and order types. The
   * caller guarantees the identity and precision fields of the symbol are present.
   *
   * @param symbol the raw symbol from the exchange info
   * @return the metadata for that symbol
   */
  private static InstrumentMetaData toSpotInstrumentMetaData(Symbol symbol) {
    int pairPrecision = 8;
    int amountPrecision = 8;

    BigDecimal minQty = null;
    BigDecimal maxQty = null;
    BigDecimal stepSize = null;

    BigDecimal priceStepSize = null;

    BigDecimal counterMinQty = null;
    BigDecimal counterMaxQty = null;
    BigDecimal counterMaxQtyFallback = null;

    for (Filter filter : symbol.getFilters()) {
      switch (filter.getFilterType()) {
        case "PRICE_FILTER":
          priceStepSize = new BigDecimal(filter.getTickSize()).stripTrailingZeros();
          pairPrecision = Math.min(pairPrecision, numberOfDecimals(filter.getTickSize()));
          // why was here maxPrice as maxQty? used as fallback, but...
          counterMaxQtyFallback = new BigDecimal(filter.getMaxPrice()).stripTrailingZeros();
          break;
        case "LOT_SIZE":
          amountPrecision = Math.min(amountPrecision, numberOfDecimals(filter.getStepSize()));
          minQty = new BigDecimal(filter.getMinQty()).stripTrailingZeros();
          maxQty = new BigDecimal(filter.getMaxQty()).stripTrailingZeros();
          stepSize = new BigDecimal(filter.getStepSize()).stripTrailingZeros();
          break;
        // US Binance
        case "MIN_NOTIONAL":
          counterMinQty =
              (filter.getMinNotional() != null)
                  ? new BigDecimal(filter.getMinNotional()).stripTrailingZeros()
                  : null;
          break;
        // NOT US Binance
        case "NOTIONAL":
          counterMinQty =
              (filter.getMinNotional() != null)
                  ? new BigDecimal(filter.getMinNotional()).stripTrailingZeros()
                  : null;
          counterMaxQty =
              (filter.getMaxNotional() != null)
                  ? new BigDecimal(filter.getMaxNotional()).stripTrailingZeros()
                  : null;
          break;
      }
    }

    if (counterMaxQty == null) {
      counterMaxQty = counterMaxQtyFallback;
    }

    return InstrumentMetaData.builder()
        .tradingFee(BigDecimal.valueOf(0.1))
        .minimumAmount(minQty)
        .maximumAmount(maxQty)
        .counterMinimumAmount(counterMinQty)
        .counterMaximumAmount(counterMaxQty)
        .volumeScale(amountPrecision)
        .priceScale(pairPrecision)
        .priceStepSize(priceStepSize)
        .amountStepSize(stepSize)
        .marketOrderEnabled(Arrays.asList(symbol.getOrderTypes()).contains("MARKET"))
        .status(mapBinanceStatus(symbol.getStatus()))
        .statusRaw(symbol.getStatus())
        .orderRestriction(mapBinanceRestriction(symbol.getStatus()))
        .specialTreatment(false)
        .build();
  }

  /**
   * Maps a raw Binance symbol status to an {@link InstrumentStatus}. The same table applies to spot
   * and futures. For spot, {@code BREAK} is the status Binance leaves behind on permanently
   * delisted legacy pairs, so it maps to {@link InstrumentStatus#DELISTED}; {@code HALT} and {@code
   * END_OF_DAY} are the temporary interruptions.
   *
   * @param raw the raw status string from the exchange, may be null
   * @return the mapped status, {@link InstrumentStatus#UNKNOWN} for unmapped values
   */
  static InstrumentStatus mapBinanceStatus(String raw) {
    if (raw == null) {
      return InstrumentStatus.UNKNOWN;
    }
    switch (raw) {
      case "TRADING":
      case "CANCEL_ONLY":
        return InstrumentStatus.TRADING;
      case "HALT":
      case "END_OF_DAY":
      case "POST_TRADING":
      case "AUCTION_MATCH":
        return InstrumentStatus.HALTED;
      case "PENDING_TRADING":
      case "PRE_TRADING":
        return InstrumentStatus.PENDING_LISTING;
      case "SETTLING":
      case "PRE_SETTLE":
        return InstrumentStatus.DELISTING;
      case "PRE_DELIVERING":
      case "DELIVERING":
      case "DELIVERED":
        return InstrumentStatus.EXPIRED;
      case "BREAK":
      case "CLOSE":
        return InstrumentStatus.DELISTED;
      default:
        return InstrumentStatus.UNKNOWN;
    }
  }

  /**
   * Maps a raw Binance symbol status to an {@link OrderRestriction}. Binance only restricts
   * tradable symbols via {@code CANCEL_ONLY}.
   *
   * @param raw the raw status string from the exchange, may be null
   * @return the mapped restriction, or null when the status implies no restriction
   */
  static OrderRestriction mapBinanceRestriction(String raw) {
    if ("CANCEL_ONLY".equals(raw)) {
      return OrderRestriction.CANCEL_ONLY;
    }
    return null;
  }

  private static int numberOfDecimals(String value) {
    return new BigDecimal(value).stripTrailingZeros().scale();
  }

  public static FundingRates adaptFundingRates(List<BinanceFundingRate> binanceFundingRates) {
    List<FundingRate> fundingRates = new ArrayList<>();

    binanceFundingRates.stream()
        .filter(binanceFundingRate -> binanceFundingRate.getNextFundingTime().getTime() != 0)
        .forEach(binanceFundingRate -> fundingRates.add(adaptFundingRate(binanceFundingRate)));

    return new FundingRates(fundingRates);
  }

  public static FundingRate adaptFundingRate(BinanceFundingRate binanceFundingRate) {
    return new FundingRate.Builder()
        .fundingRate1h(
            binanceFundingRate
                .getLastFundingRate()
                .divide(
                    BigDecimal.valueOf(8),
                    binanceFundingRate.getLastFundingRate().scale(),
                    RoundingMode.HALF_EVEN))
        .fundingRate(binanceFundingRate.getLastFundingRate())
        .instrument(binanceFundingRate.getInstrument())
        .fundingRateDate(binanceFundingRate.getNextFundingTime())
        .fundingRateEffectiveInMinutes(
            TimeUnit.MILLISECONDS.toMinutes(
                binanceFundingRate.getNextFundingTime().getTime()
                    - binanceFundingRate.getTime().getTime()))
        .build();
  }

  public static String getPositionSide(Order order) {
    OrderHedgeMode hedgeMode =
        getOrderFlag(order, OrderHedgeMode.class).orElse(OrderHedgeMode.ONEWAY);
    String positionSide = null;
    if (hedgeMode.equals(OrderHedgeMode.TWOWAY)) {
      positionSide = "LONG";
      switch (order.getType()) {
        case ASK:
        case EXIT_ASK:
          {
            positionSide = "SHORT";
            break;
          }
        case BID:
        case EXIT_BID:
          {
            break;
          }
      }
    }
    return positionSide;
  }

  public static <T extends IOrderFlags> Optional<T> getOrderFlag(Order order, Class<T> clazz) {
    return (Optional<T>)
        order.getOrderFlags().stream()
            .filter(flag -> clazz.isAssignableFrom(flag.getClass()))
            .findFirst();
  }
}
