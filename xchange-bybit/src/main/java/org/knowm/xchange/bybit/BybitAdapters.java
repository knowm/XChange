package org.knowm.xchange.bybit;

import static org.knowm.xchange.bybit.dto.BybitCategory.*;
import static org.knowm.xchange.bybit.dto.marketdata.instruments.option.BybitOptionInstrumentInfo.OptionType.CALL;
import static org.knowm.xchange.dto.trade.OrderHedgeMode.TWOWAY;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.*;
import org.knowm.xchange.bybit.dto.BybitCategory;
import org.knowm.xchange.bybit.dto.BybitResult;
import org.knowm.xchange.bybit.dto.account.allcoins.BybitAllCoinBalance;
import org.knowm.xchange.bybit.dto.account.allcoins.BybitAllCoinsBalance;
import org.knowm.xchange.bybit.dto.account.walletbalance.BybitCoinWalletBalance;
import org.knowm.xchange.bybit.dto.marketdata.BybitKline;
import org.knowm.xchange.bybit.dto.marketdata.BybitKlines;
import org.knowm.xchange.bybit.dto.marketdata.candles.BybitCandleStickInterval;
import org.knowm.xchange.bybit.dto.marketdata.instruments.BybitInstrumentInfo;
import org.knowm.xchange.bybit.dto.marketdata.instruments.linear.BybitLinearInverseInstrumentInfo;
import org.knowm.xchange.bybit.dto.marketdata.instruments.linear.BybitLinearInverseInstrumentInfo.ContractType;
import org.knowm.xchange.bybit.dto.marketdata.instruments.option.BybitOptionInstrumentInfo;
import org.knowm.xchange.bybit.dto.marketdata.instruments.spot.BybitSpotInstrumentInfo;
import org.knowm.xchange.bybit.dto.marketdata.tickers.BybitTicker;
import org.knowm.xchange.bybit.dto.marketdata.tickers.linear.BybitLinearInverseTicker;
import org.knowm.xchange.bybit.dto.marketdata.tickers.option.BybitOptionTicker;
import org.knowm.xchange.bybit.dto.marketdata.tickers.spot.BybitSpotTicker;
import org.knowm.xchange.bybit.dto.trade.*;
import org.knowm.xchange.bybit.dto.trade.details.BybitOrderDetail;
import org.knowm.xchange.bybit.dto.trade.details.BybitTimeInForce;
import org.knowm.xchange.bybit.service.BybitException;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.derivative.OptionsContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.IOrderFlags;
import org.knowm.xchange.dto.Order.OrderStatus;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.account.Wallet;
import org.knowm.xchange.dto.marketdata.CandleStick;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.marketdata.CandleStickInterval;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Ticker.Builder;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.OrderHedgeMode;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.instrument.Instrument;

public class BybitAdapters {

  private static final ThreadLocal<SimpleDateFormat> OPTION_DATE_FORMAT =
      ThreadLocal.withInitial(() -> new SimpleDateFormat("ddMMMyy", Locale.US));
  public static final List<String> QUOTE_CURRENCIES =
      Arrays.asList(
          "USDT", "USDC", "USDE", "EUR", "BRL", "PLN", "TRY", "SOL", "BTC", "ETH", "DAI", "BRZ");

  public static BybitCandleStickInterval toBybitCandleStickInterval(CandleStickInterval interval) {
    switch (interval) {
      case m1:
        return BybitCandleStickInterval.m1;
      case m3:
        return BybitCandleStickInterval.m3;
      case m5:
        return BybitCandleStickInterval.m5;
      case m15:
        return BybitCandleStickInterval.m15;
      case m30:
        return BybitCandleStickInterval.m30;
      case h1:
        return BybitCandleStickInterval.m60;
      case h2:
        return BybitCandleStickInterval.m120;
      case h6:
        return BybitCandleStickInterval.m360;
      case h12:
        return BybitCandleStickInterval.m720;
      case d1:
        return BybitCandleStickInterval.d1;
      case w1:
        return BybitCandleStickInterval.w1;
      case M1:
        return BybitCandleStickInterval.M1;
      default:
        throw new IllegalArgumentException("Unsupported interval: " + interval);
    }
  }

  public static Wallet adaptBybitBalances(List<BybitCoinWalletBalance> coinWalletBalances) {
    List<Balance> balances = new ArrayList<>(coinWalletBalances.size());
    for (BybitCoinWalletBalance bybitCoinBalance : coinWalletBalances) {
      BigDecimal availableToWithdraw =
          bybitCoinBalance.getAvailableToWithdraw().isEmpty()
              ? BigDecimal.ZERO
              : new BigDecimal(bybitCoinBalance.getAvailableToWithdraw());
      balances.add(
          new Balance(
              new Currency(bybitCoinBalance.getCoin()),
              new BigDecimal(bybitCoinBalance.getEquity()),
              availableToWithdraw));
    }
    return Wallet.Builder.from(balances).build();
  }

  public static Wallet adaptBybitBalances(BybitAllCoinsBalance allCoinsBalance) {
    List<Balance> balances = new ArrayList<>(allCoinsBalance.getBalance().size());
    for (BybitAllCoinBalance coinBalance : allCoinsBalance.getBalance()) {
      balances.add(
          new Balance(
              new Currency(coinBalance.getCoin()),
              coinBalance.getWalletBalance(),
              coinBalance.getTransferBalance()));
    }
    return Wallet.Builder.from(balances).build();
  }

  public static BybitSide getSideString(Order.OrderType type) {
    if (type == Order.OrderType.ASK || type == OrderType.EXIT_BID) {
      return BybitSide.SELL;
    }
    if (type == Order.OrderType.BID || type == OrderType.EXIT_ASK) {
      return BybitSide.BUY;
    }
    throw new IllegalArgumentException("invalid order type");
  }

  public static Order.OrderType getOrderType(BybitSide side) {
    if ("sell".equalsIgnoreCase(side.name())) {
      return Order.OrderType.ASK;
    }
    if ("buy".equalsIgnoreCase(side.name())) {
      return Order.OrderType.BID;
    }
    throw new IllegalArgumentException("invalid order type");
  }

  /**
   * Converts instruments to Bybit symbols. For futures contracts, the prompt must represent the
   * date.
   */
  public static String convertToBybitSymbol(Instrument instrument) {
    BybitCategory category = getCategory(instrument);
    FuturesContract futuresContract;

    switch (category) {
      case SPOT:
        return String.format("%s%s", instrument.getBase(), instrument.getCounter()).toUpperCase();
      case LINEAR:
        futuresContract = (FuturesContract) instrument;
        if (futuresContract.isPerpetual() && !instrument.getCounter().getSymbol().equals("USDC")) {
          // eg. contractType: LINEAR_PERPETUAL, symbol: ETHUSDT, base: ETH, quote: USDT
          return String.format("%s%s", instrument.getBase(), instrument.getCounter());
        } else if (futuresContract.isPerpetual()
            && instrument.getCounter().getSymbol().equals("USDC")) {
          // eg. contractType: LINEAR_PERPETUAL, symbol: ETHPERP, base: ETH, quote: USDC
          return String.format("%sPERP", instrument.getBase());
        } else { // USDT FUTURES, symbol: ETH-USDT-02FEB24, base: ETH, quote: USDT
          if (instrument.getCounter().getSymbol().equals("USDT")) {
            return String.format("%sUSDT-%s", instrument.getBase(), futuresContract.getPrompt());
          }
          // eg. contractType: USDC FUTURES, symbol: ETH-02FEB24, base: ETH, quote: USDC
          else {
            return String.format("%s-%s", instrument.getBase(), futuresContract.getPrompt());
          }
        }
      case INVERSE:
        futuresContract = (FuturesContract) instrument;
        // eg. contractType: INVERSE_FUTURES, symbol: ETHUSDH24, base: ETH, quote: USD
        return String.format(
                "%s%s%s",
                futuresContract.getBase(),
                futuresContract.getCounter(),
                futuresContract.isPerpetual() ? "" : futuresContract.getPrompt())
            .toUpperCase();
      case OPTION:
        OptionsContract optionsContract = ((OptionsContract) instrument);
        return String.format(
                "%s-%s-%s-%s",
                optionsContract.getBase(),
                OPTION_DATE_FORMAT.get().format(optionsContract.getExpireDate()),
                optionsContract.getStrike(),
                optionsContract.getType().equals(OptionsContract.OptionType.PUT) ? "P" : "C")
            .toUpperCase();
      default:
        throw new IllegalStateException("Unexpected value: " + category);
    }
  }

  public static CurrencyPair guessSymbol(String symbol) {
    for (String quoteCurrency : QUOTE_CURRENCIES) {
      if (symbol.endsWith(quoteCurrency)) {
        int splitIndex = symbol.lastIndexOf(quoteCurrency);
        return new CurrencyPair(symbol.substring(0, splitIndex), symbol.substring(splitIndex));
      }
    }
    int splitIndex = symbol.length() - 3;
    return new CurrencyPair(symbol.substring(0, splitIndex), symbol.substring(splitIndex));
  }

  public static Instrument adaptInstrumentInfo(BybitInstrumentInfo instrumentInfo) {
    if (instrumentInfo instanceof BybitSpotInstrumentInfo) {
      return new CurrencyPair(instrumentInfo.getBaseCoin(), instrumentInfo.getQuoteCoin());

    } else if (instrumentInfo instanceof BybitLinearInverseInstrumentInfo) {
      return new FuturesContract(
          new CurrencyPair(instrumentInfo.getBaseCoin(), instrumentInfo.getQuoteCoin()),
          BybitAdapters.getPrompt((BybitLinearInverseInstrumentInfo) instrumentInfo));

    } else if (instrumentInfo instanceof BybitOptionInstrumentInfo) {
      try {
        BybitOptionInstrumentInfo optionInstrumentInfo = (BybitOptionInstrumentInfo) instrumentInfo;

        String[] parts = optionInstrumentInfo.getSymbol().split("-");
        String expireDateString = parts[1];
        BigDecimal strike = new BigDecimal(parts[2]);

        return new OptionsContract.Builder()
            .currencyPair(
                new CurrencyPair(instrumentInfo.getBaseCoin(), instrumentInfo.getQuoteCoin()))
            .expireDate(OPTION_DATE_FORMAT.get().parse(expireDateString))
            .strike(strike)
            .type(
                optionInstrumentInfo.getOptionsType().equals(CALL)
                    ? OptionsContract.OptionType.CALL
                    : OptionsContract.OptionType.PUT)
            .build();
      } catch (ParseException e) {
        throw new ExchangeException("Unable to convert instrument info.", e);
      }
    }

    throw new IllegalStateException(
        "Unexpected instrument info instance: " + instrumentInfo.getClass().getSimpleName());
  }

  public static InstrumentMetaData symbolToCurrencyPairMetaData(
      BybitSpotInstrumentInfo instrumentInfo) {
    return InstrumentMetaData.builder()
        .marketOrderEnabled(true)
        .minimumAmount(instrumentInfo.getLotSizeFilter().getMinOrderQty())
        .maximumAmount(instrumentInfo.getLotSizeFilter().getMaxOrderQty())
        .counterMinimumAmount(instrumentInfo.getLotSizeFilter().getMinOrderAmt())
        .counterMaximumAmount(instrumentInfo.getLotSizeFilter().getMaxOrderAmt())
        .priceScale(instrumentInfo.getPriceFilter().getTickSize().scale())
        .volumeScale(instrumentInfo.getLotSizeFilter().getBasePrecision().scale())
        .amountStepSize(instrumentInfo.getLotSizeFilter().getBasePrecision())
        .priceStepSize(instrumentInfo.getPriceFilter().getTickSize())
        .status(mapBybitStatus(instrumentInfo.getStatus(), false))
        .statusRaw(rawStatus(instrumentInfo.getStatus()))
        .specialTreatment(false)
        .build();
  }

  public static InstrumentMetaData symbolToCurrencyPairMetaData(
      BybitLinearInverseInstrumentInfo instrumentInfo) {
    // Perpetual contracts never expire, so their deliveryTime is a delisting hint; futures expire
    ContractType contractType = instrumentInfo.getContractType();
    boolean expiresByContract =
        contractType == ContractType.LINEAR_FUTURES || contractType == ContractType.INVERSE_FUTURES;
    Instant expirationDate =
        expiresByContract ? toInstantOrNull(instrumentInfo.getDeliveryTime()) : null;
    Instant delistingDate =
        expiresByContract ? null : toInstantOrNull(instrumentInfo.getDeliveryTime());
    return InstrumentMetaData.builder()
        .marketOrderEnabled(true)
        .minimumAmount(instrumentInfo.getLotSizeFilter().getMinOrderQty())
        .maximumAmount(instrumentInfo.getLotSizeFilter().getMaxOrderQty())
        .priceScale(instrumentInfo.getPriceFilter().getTickSize().scale())
        .priceStepSize(instrumentInfo.getPriceFilter().getTickSize())
        .tradingFee(instrumentInfo.getDeliveryFeeRate())
        .volumeScale(instrumentInfo.getLotSizeFilter().getQtyStep().scale())
        .amountStepSize(instrumentInfo.getLotSizeFilter().getQtyStep())
        .counterMinimumAmount(instrumentInfo.getLotSizeFilter().getMinNotionalValue())
        .status(mapBybitStatus(instrumentInfo.getStatus(), expiresByContract))
        .statusRaw(rawStatus(instrumentInfo.getStatus()))
        .listingDate(toInstantOrNull(instrumentInfo.getLaunchTime()))
        .expirationDate(expirationDate)
        .delistingDate(delistingDate)
        .specialTreatment(false)
        .build();
  }

  public static InstrumentMetaData symbolToCurrencyPairMetaData(
      BybitOptionInstrumentInfo instrumentInfo) {
    // Option contracts always expire, so deliveryTime is their expiration
    return InstrumentMetaData.builder()
        .marketOrderEnabled(true)
        .minimumAmount(instrumentInfo.getLotSizeFilter().getMinOrderQty())
        .maximumAmount(instrumentInfo.getLotSizeFilter().getMaxOrderQty())
        .priceScale(instrumentInfo.getPriceFilter().getTickSize().scale())
        .priceStepSize(instrumentInfo.getPriceFilter().getTickSize())
        .tradingFee(instrumentInfo.getDeliveryFeeRate())
        .status(mapBybitStatus(instrumentInfo.getStatus(), true))
        .statusRaw(rawStatus(instrumentInfo.getStatus()))
        .listingDate(toInstantOrNull(instrumentInfo.getLaunchTime()))
        .expirationDate(toInstantOrNull(instrumentInfo.getDeliveryTime()))
        .specialTreatment(false)
        .build();
  }

  /**
   * Maps a Bybit v5 instrument status to an {@link InstrumentStatus}. A {@code Closed} instrument
   * that expired as a futures or option contract maps to {@link InstrumentStatus#EXPIRED}, while a
   * {@code Closed} perpetual (or spot) instrument maps to {@link InstrumentStatus#DELISTED}. The v5
   * API never reports {@code Settling}, so it is intentionally left unmapped and falls through to
   * {@link InstrumentStatus#UNKNOWN}.
   *
   * @param status the parsed status, may be null
   * @param expiresByContract true for futures and option contract types, false for perpetual and
   *     spot instruments
   * @return the mapped status, {@link InstrumentStatus#UNKNOWN} for unmapped values
   */
  static InstrumentStatus mapBybitStatus(
      BybitInstrumentInfo.InstrumentStatus status, boolean expiresByContract) {
    if (status == null) {
      return InstrumentStatus.UNKNOWN;
    }
    switch (status) {
      case PRE_LAUNCH:
      case PENDING_OPEN:
        return InstrumentStatus.PENDING_LISTING;
      case TRADING:
        return InstrumentStatus.TRADING;
      case DELIVERING:
        return InstrumentStatus.EXPIRED;
      case CLOSED:
        return expiresByContract ? InstrumentStatus.EXPIRED : InstrumentStatus.DELISTED;
      default:
        return InstrumentStatus.UNKNOWN;
    }
  }

  /**
   * Returns the raw status string Bybit reports for a parsed status, so it can be stored
   * uninterpreted in {@code statusRaw}. The DTO enum keeps only the {@code @JsonProperty} mapping,
   * the original string is reconstructed here.
   *
   * @param status the parsed status, may be null
   * @return the raw exchange string, or null
   */
  private static String rawStatus(BybitInstrumentInfo.InstrumentStatus status) {
    if (status == null) {
      return null;
    }
    switch (status) {
      case PRE_LAUNCH:
        return "PreLaunch";
      case PENDING_OPEN:
        return "PendingOpen";
      case TRADING:
        return "Trading";
      case SETTLING:
        return "Settling";
      case DELIVERING:
        return "Delivering";
      case CLOSED:
        return "Closed";
      default:
        return status.name();
    }
  }

  /**
   * Converts a Bybit millisecond-epoch timestamp already parsed into a {@link Date}. Bybit signals
   * an absent timestamp with 0 (for example the deliveryTime of a perpetual contract).
   *
   * @param date the parsed date, may be null
   * @return the instant, or null for sentinel values
   */
  private static Instant toInstantOrNull(Date date) {
    if (date == null || date.getTime() <= 0) {
      return null;
    }
    return date.toInstant();
  }

  public static Order adaptBybitOrderDetails(
      BybitOrderDetail bybitOrderResult, BybitCategory category) {
    Instrument instrument = convertBybitSymbolToInstrument(bybitOrderResult.getSymbol(), category);
    Order.Builder builder;

    switch (bybitOrderResult.getOrderType()) {
      case MARKET:
        builder = new MarketOrder.Builder(adaptOrderType(bybitOrderResult), instrument);
        break;
      case LIMIT:
        builder =
            new LimitOrder.Builder(adaptOrderType(bybitOrderResult), instrument)
                .limitPrice(bybitOrderResult.getPrice());
        break;
      default:
        throw new IllegalStateException("Unexpected value: " + bybitOrderResult.getOrderType());
    }

    String feeCurrency = bybitOrderResult.getFeeCurrency();
    // cumFeeDetail is the authoritative fee source for linear/spot; Order supports only a single
    // fee amount, so the first map entry is used for fee/feeCurrency
    Map.Entry<String, String> feeDetail = firstFeeDetail(bybitOrderResult.getCumFeeDetail());
    BigDecimal fee =
        feeDetail != null
            ? parseBigDecimalOrNull(feeDetail.getValue())
            : bybitOrderResult.getCumExecFee();
    String effectiveFeeCurrency = feeDetail != null ? feeDetail.getKey() : feeCurrency;

    return builder
        .orderType(getOrderType(bybitOrderResult.getSide()))
        .originalAmount(
            adaptOriginalAmount(
                category,
                bybitOrderResult.getOrderType(),
                bybitOrderResult.getSide(),
                bybitOrderResult.getMarketUnit(),
                bybitOrderResult.getQty(),
                bybitOrderResult.getAvgPrice()))
        .cumulativeAmount(bybitOrderResult.getCumExecQty())
        .fee(fee)
        .id(bybitOrderResult.getOrderId())
        .timestamp(bybitOrderResult.getCreatedTime())
        .averagePrice(bybitOrderResult.getAvgPrice())
        .orderStatus(adaptBybitOrderStatus(bybitOrderResult.getOrderStatus()))
        .feeCurrency(
            effectiveFeeCurrency == null || effectiveFeeCurrency.isEmpty()
                ? null
                : new Currency(effectiveFeeCurrency))
        .build();
  }

  /** Returns the first entry of Bybit's {@code cumFeeDetail} map, or null when it is empty. */
  public static Map.Entry<String, String> firstFeeDetail(Map<String, String> cumFeeDetail) {
    if (cumFeeDetail == null || cumFeeDetail.isEmpty()) {
      return null;
    }
    return cumFeeDetail.entrySet().iterator().next();
  }

  public static BigDecimal parseBigDecimalOrNull(String value) {
    return value == null || value.isEmpty() ? null : new BigDecimal(value);
  }

  /**
   * Bybit spot market buy orders are created "by value" by default: their {@code qty} is
   * denominated in the quote currency (see the {@code marketUnit} field, {@code quoteCoin} is the
   * default for market buys, {@code baseCoin} for market sells). XChange expects order amounts in
   * the base currency, so the quote amount is converted using the average fill price, but only once
   * the order has fills (fully or partially filled). An unexecuted market buy keeps its raw {@code
   * qty}, because there is no fill price to convert it by.
   */
  public static BigDecimal adaptOriginalAmount(
      BybitCategory category,
      BybitOrderType orderType,
      BybitSide side,
      String marketUnit,
      BigDecimal qty,
      BigDecimal avgPrice) {
    if (category == SPOT
        && orderType == BybitOrderType.MARKET
        && qty != null
        && avgPrice != null
        && avgPrice.compareTo(BigDecimal.ZERO) > 0
        && ("quoteCoin".equals(marketUnit)
            || (marketUnit == null || marketUnit.isEmpty()) && side == BybitSide.BUY)) {
      return qty.divide(avgPrice, MathContext.DECIMAL128);
    }
    return qty;
  }

  private static OrderType adaptOrderType(BybitOrderDetail bybitOrderResult) {
    switch (bybitOrderResult.getSide()) {
      case BUY:
        return OrderType.BID;
      case SELL:
        return OrderType.ASK;
      default:
        throw new IllegalStateException("Unexpected value: " + bybitOrderResult.getSide());
    }
  }

  public static OrderStatus adaptBybitOrderStatus(BybitOrderStatus orderStatus) {
    switch (orderStatus) {
      case CREATED:
        return OrderStatus.OPEN;
      case NEW:
        return OrderStatus.NEW;
      case REJECTED:
        return OrderStatus.REJECTED;
      case PARTIALLY_FILLED:
      case ACTIVE:
        return OrderStatus.PARTIALLY_FILLED;
      case PARTIALLY_FILLED_CANCELED:
        return OrderStatus.PARTIALLY_CANCELED;
      case FILLED:
        return OrderStatus.FILLED;
      case CANCELLED:
        return OrderStatus.CANCELED;
      case UNTRIGGERED:
      case TRIGGERED:
        return OrderStatus.UNKNOWN;
      case DEACTIVATED:
        return OrderStatus.STOPPED;
      default:
        throw new IllegalStateException("Unexpected value: " + orderStatus);
    }
  }

  public static <T> BybitException createBybitExceptionFromResult(BybitResult<T> bybitResult) {
    return new BybitException(
        bybitResult.getRetCode(), bybitResult.getRetMsg(), bybitResult.getRetExtInfo());
  }

  public static BybitCategory getCategory(Instrument instrument) {
    if (instrument instanceof CurrencyPair) {
      return BybitCategory.SPOT;
    } else if (instrument instanceof FuturesContract) {
      return BybitAdapters.isInverse(instrument) ? INVERSE : BybitCategory.LINEAR;
    } else if (instrument instanceof OptionsContract) {
      return OPTION;
    }
    throw new IllegalStateException(
        "Unexpected instrument instance type: " + instrument.getClass().getSimpleName());
  }

  public static String getPrompt(BybitLinearInverseInstrumentInfo instrumentInfo) {
    switch (instrumentInfo.getContractType()) {
      case INVERSE_PERPETUAL:
      case LINEAR_PERPETUAL:
        return "PERP";
      case LINEAR_FUTURES:
        return instrumentInfo.getSymbol().split("-")[1];
      case INVERSE_FUTURES:
        return instrumentInfo
            .getSymbol()
            .replace(instrumentInfo.getBaseCoin() + instrumentInfo.getQuoteCoin(), "");
      default:
        throw new IllegalStateException("Unexpected value: " + instrumentInfo.getContractType());
    }
  }

  public static Boolean isInverse(Instrument pair) {
    return pair instanceof FuturesContract && pair.getCounter().equals(Currency.USD);
  }

  public static Ticker adaptBybitLinearInverseTicker(
      Instrument instrument, Date time, BybitLinearInverseTicker bybitTicker) {
    return adaptBybitTickerBuilder(instrument, time, bybitTicker)
        .open(bybitTicker.getPrevPrice24h())
        .percentageChange(bybitTicker.getPrice24hPcnt())
        .build();
  }

  public static Ticker adaptBybitSpotTicker(
      Instrument instrument, Date time, BybitSpotTicker bybitTicker) {
    return adaptBybitTickerBuilder(instrument, time, bybitTicker)
        .open(bybitTicker.getPrevPrice24h())
        .percentageChange(bybitTicker.getPrice24hPcnt())
        .build();
  }

  public static Ticker adaptBybitOptionTicker(
      Instrument instrument, Date time, BybitOptionTicker bybitTicker) {
    return adaptBybitTickerBuilder(instrument, time, bybitTicker).build();
  }

  private static Builder adaptBybitTickerBuilder(
      Instrument instrument, Date time, BybitTicker bybitTicker) {
    return new Ticker.Builder()
        .timestamp(time)
        .instrument(instrument)
        .last(bybitTicker.getLastPrice())
        .bid(bybitTicker.getBid1Price())
        .bidSize(bybitTicker.getBid1Size())
        .ask(bybitTicker.getAsk1Price())
        .askSize(bybitTicker.getAsk1Size())
        .high(bybitTicker.getHighPrice24h())
        .low(bybitTicker.getLowPrice24h())
        .quoteVolume(bybitTicker.getTurnover24h())
        .volume(bybitTicker.getVolume24h());
  }

  public static Instrument convertBybitSymbolToInstrument(String symbol, BybitCategory category) {
    switch (category) {
      case SPOT:
        {
          return guessSymbol(symbol);
        }
      case LINEAR:
        {
          if (symbol.endsWith("USDT")) {
            int splitIndex = symbol.lastIndexOf("USDT");
            return new FuturesContract(
                new CurrencyPair(symbol.substring(0, splitIndex), "USDT"), "PERP");
          }
          if (symbol.endsWith("PERP")) {
            int splitIndex = symbol.lastIndexOf("PERP");
            return new FuturesContract(
                new CurrencyPair(symbol.substring(0, splitIndex), "USDC"), "PERP");
          }
          // USDT & USDC Futures
          int splitIndex = symbol.lastIndexOf("-");
          if (symbol.contains("USDT")) // USDT
          {
            return new FuturesContract(
                new CurrencyPair(symbol.substring(0, splitIndex - 4), "USDT"),
                symbol.substring(splitIndex + 1));
          }
          return new FuturesContract( // USDC
              new CurrencyPair(symbol.substring(0, splitIndex), "USDC"),
              symbol.substring(splitIndex + 1));
        }
      case INVERSE:
        {
          int splitIndex = symbol.lastIndexOf("USD");
          String perp = symbol.length() > splitIndex + 3 ? symbol.substring(splitIndex + 3) : "";
          return new FuturesContract(
              new CurrencyPair(symbol.substring(0, splitIndex), "USD"), perp);
        }
      case OPTION:
        {
          DateTimeFormatter dateParser =
              new DateTimeFormatterBuilder()
                  .parseCaseInsensitive()
                  .appendPattern("ddLLLyy")
                  .toFormatter(Locale.US);
          DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("yyMMdd");
          String[] tokens = symbol.split("-");
          String base = tokens[0];
          String quote = "USDC";
          String date = dateFormat.format(LocalDate.parse(tokens[1], dateParser));
          BigDecimal strike = new BigDecimal(tokens[2]);
          return new OptionsContract(
              base + "/" + quote + "/" + date + "/" + strike + "/" + tokens[3]);
        }
    }
    return null;
  }

  public static BybitPlaceOrderPayload adaptMarketOrder(
      MarketOrder marketOrder, BybitCategory category) {
    int positionIdx = getPositionIdx(marketOrder);
    boolean reduceOnly =
        marketOrder.getType().equals(OrderType.EXIT_ASK)
            || marketOrder.getType().equals(OrderType.EXIT_BID);
    BybitPlaceOrderPayload payload =
        new BybitPlaceOrderPayload(
            category,
            convertToBybitSymbol(marketOrder.getInstrument()),
            BybitAdapters.getSideString(marketOrder.getType()),
            BybitOrderType.MARKET,
            marketOrder.getOriginalAmount(),
            marketOrder.getUserReference(),
            positionIdx,
            null);

    if (reduceOnly) {
      payload.setReduceOnly("true");
    }
    if (category.equals(SPOT)) payload.setMarketUnit("baseCoin");
    payload.setTimeInForce(BybitTimeInForce.IOC.getValue());
    return payload;
  }

  public static BybitPlaceOrderPayload adaptLimitOrder(
      LimitOrder limitOrder, BybitCategory category) {
    BybitTimeInForce timeInForce =
        getOrderFlag(limitOrder, BybitTimeInForce.class).orElse(BybitTimeInForce.GTC);
    int positionIdx = BybitAdapters.getPositionIdx(limitOrder);
    boolean reduceOnly =
        limitOrder.getType().equals(OrderType.EXIT_ASK)
            || limitOrder.getType().equals(OrderType.EXIT_BID);
    BybitPlaceOrderPayload payload =
        new BybitPlaceOrderPayload(
            category,
            convertToBybitSymbol(limitOrder.getInstrument()),
            BybitAdapters.getSideString(limitOrder.getType()),
            BybitOrderType.LIMIT,
            limitOrder.getOriginalAmount(),
            limitOrder.getUserReference(),
            positionIdx,
            limitOrder.getLimitPrice());
    // stopLoss, slTriggerBy, slLimitPrice and slOrderType - not realized yet
    //    if (stopLoss != null && slTriggerBy != null && slLimitPrice != null && slOrderType !=
    // null) {
    //      payload.setStopLoss(stopLoss.toString());
    //      payload.setSlTriggerBy(slTriggerBy.getValue());
    //      payload.setSlLimitPrice(slLimitPrice.toString());
    //      payload.setSlOrderType(slOrderType.getValue());
    //      if (slOrderType.equals(MARKET)) {
    //        payload.setTpslMode(FULL.getValue());
    //      } else {
    //        payload.setTpslMode(PARTIAL.getValue());
    //      }
    //    }
    if (reduceOnly) {
      payload.setReduceOnly("true");
    }
    payload.setTimeInForce(timeInForce.getValue());
    return payload;
  }

  public static int getPositionIdx(Order order) {
    OrderHedgeMode hedgeMode =
        getOrderFlag(order, OrderHedgeMode.class).orElse(OrderHedgeMode.ONEWAY);
    int positionIdx = 0;
    if (hedgeMode.equals(TWOWAY)) {
      positionIdx = 1;
      switch (order.getType()) {
        case ASK:
        case EXIT_ASK:
          {
            positionIdx = 2;
            break;
          }
        case BID:
        case EXIT_BID:
          {
            break;
          }
      }
    }
    return positionIdx;
  }

  public static <T extends IOrderFlags> Optional<T> getOrderFlag(Order order, Class<T> clazz) {
    return (Optional<T>)
        order.getOrderFlags().stream()
            .filter(flag -> clazz.isAssignableFrom(flag.getClass()))
            .findFirst();
  }

  public static BybitAmendOrderPayload adaptChangeOrder(LimitOrder order, BybitCategory category) {
    return new BybitAmendOrderPayload(
        category,
        convertToBybitSymbol(order.getInstrument()),
        order.getId(),
        order.getUserReference(),
        null,
        // conditional
        order.getOriginalAmount() == null ? null : order.getOriginalAmount().toPlainString(),
        // conditional
        order.getLimitPrice() == null ? null : order.getLimitPrice().toPlainString(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public static CandleStickData adaptCandleStickData(
      BybitKlines bybitKlines, BybitCategory category) {
    Instrument instrument = convertBybitSymbolToInstrument(bybitKlines.getSymbol(), category);
    List<CandleStick> candleSticks = new ArrayList<>();
    for (BybitKline bybitKline : bybitKlines.getList()) {
      candleSticks.add(adaptBybitKline(bybitKline));
    }
    return new CandleStickData(instrument, candleSticks);
  }

  private static CandleStick adaptBybitKline(BybitKline bybitKline) {
    return new CandleStick.Builder()
        .timestamp(Instant.ofEpochMilli(Long.parseLong(bybitKline.getStartTime())))
        .open(new BigDecimal(bybitKline.getOpenPrice()))
        .high(new BigDecimal(bybitKline.getHighPrice()))
        .low(new BigDecimal(bybitKline.getLowPrice()))
        .close(new BigDecimal(bybitKline.getClosePrice()))
        .volume(new BigDecimal(bybitKline.getVolume()))
        .quotaVolume(new BigDecimal(bybitKline.getTurnover()))
        .build();
  }
}
