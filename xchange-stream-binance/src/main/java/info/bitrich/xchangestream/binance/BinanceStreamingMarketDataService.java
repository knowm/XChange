package info.bitrich.xchangestream.binance;

import static info.bitrich.xchangestream.binance.BinanceSubscriptionType.KLINE;
import static info.bitrich.xchangestream.binance.BinanceSubscriptionType.TICKER_WINDOW;
import static info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper.getObjectMapper;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.binance.dto.BinanceWebsocketTransaction;
import info.bitrich.xchangestream.binance.dto.market.*;
import info.bitrich.xchangestream.binance.exceptions.UpFrontSubscriptionRequiredException;
import info.bitrich.xchangestream.core.ProductSubscription;
import info.bitrich.xchangestream.core.StreamingMarketDataService;
import info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.functions.Consumer;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.knowm.xchange.binance.BinanceAdapters;
import org.knowm.xchange.binance.BinanceErrorAdapter;
import org.knowm.xchange.binance.dto.BinanceException;
import org.knowm.xchange.binance.dto.marketdata.*;
import org.knowm.xchange.binance.service.BinanceMarketDataService;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.*;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.exceptions.RateLimitExceededException;
import org.knowm.xchange.instrument.Instrument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BinanceStreamingMarketDataService implements StreamingMarketDataService {

  private static final Logger LOG =
      LoggerFactory.getLogger(BinanceStreamingMarketDataService.class);

  private static final JavaType TICKER_TYPE = getTickerType();
  private static final JavaType WINDOW_TICKER_TYPE = getWindowTickerType();
  private static final JavaType BOOK_TICKER_TYPE = getBookTickerType();
  private static final JavaType TRADE_TYPE = getTradeType();
  private static final JavaType DEPTH_TYPE = getDepthType();

  private static final JavaType FUNDING_RATE_TYPE = getFundingRateType();
  private static final JavaType KLINE_TYPE = getKlineType();

  private final BinanceStreamingService service;
  private final String orderBookUpdateFrequencyParameter;
  private final boolean realtimeOrderBookTicker;
  private final int oderBookFetchLimitParameter;

  private final Map<Instrument, Observable<BinanceTicker24h>> tickerSubscriptions;
  private final Map<Instrument, Observable<BinanceTicker24h>> rollingWindowTickerSubscriptions;
  private final Map<Instrument, Observable<BinanceBookTicker>> bookTickerSubscriptions;
  private final Map<Instrument, Observable<OrderBook>> orderbookSubscriptions;
  private final Map<Instrument, Observable<BinanceRawTrade>> tradeSubscriptions;
  private final Map<Instrument, Observable<List<OrderBookUpdate>>> orderBookUpdatesSubscriptions;
  private final Map<Instrument, Map<KlineInterval, Observable<BinanceKline>>> klineSubscriptions;
  private final Map<Instrument, Observable<DepthBinanceWebSocketTransaction>>
      orderBookRawUpdatesSubscriptions;
  private Observable<List<BinanceTicker24h>> allRollingWindowTickerSubscriptions;
  private volatile Map<String, Integer> fundingRateInfoMap;
  private Disposable fundingRateInfoUpdate;
  private final Map<Instrument, Observable<FundingRate>> fundingRateInfoSubscriptions;

  /**
   * A scheduler for initialisation of binance order book snapshots, which is delegated to a
   * dedicated thread in order to avoid blocking of the Web Socket threads.
   */
  private static final Scheduler bookSnapshotsScheduler =
      Schedulers.from(
          Executors.newSingleThreadExecutor(
              runnable -> {
                Thread thread = new Thread(runnable, "binancefuture-book-snapshots-0");
                thread.setDaemon(true);
                return thread;
              }));

  private final ObjectMapper mapper = StreamingObjectMapperHelper.getObjectMapper();
  private final BinanceMarketDataService marketDataService;
  private final Runnable onApiCall;

  private final AtomicBoolean fallenBack = new AtomicBoolean();
  private final AtomicReference<Runnable> fallbackOnApiCall = new AtomicReference<>(() -> {});

  public BinanceStreamingMarketDataService(
      BinanceStreamingService service,
      BinanceMarketDataService marketDataService,
      Runnable onApiCall,
      final String orderBookUpdateFrequencyParameter,
      boolean realtimeOrderBookTicker,
      int oderBookFetchLimitParameter) {
    this.service = service;
    this.orderBookUpdateFrequencyParameter = orderBookUpdateFrequencyParameter;
    this.realtimeOrderBookTicker = realtimeOrderBookTicker;
    this.oderBookFetchLimitParameter = oderBookFetchLimitParameter;
    this.marketDataService = marketDataService;
    this.onApiCall = onApiCall;
    this.tickerSubscriptions = new ConcurrentHashMap<>();
    this.rollingWindowTickerSubscriptions = new ConcurrentHashMap<>();
    this.bookTickerSubscriptions = new ConcurrentHashMap<>();
    this.orderbookSubscriptions = new ConcurrentHashMap<>();
    this.tradeSubscriptions = new ConcurrentHashMap<>();
    this.orderBookUpdatesSubscriptions = new ConcurrentHashMap<>();
    this.orderBookRawUpdatesSubscriptions = new ConcurrentHashMap<>();
    this.klineSubscriptions = new ConcurrentHashMap<>();
    this.fundingRateInfoMap = new ConcurrentHashMap<>();
    this.fundingRateInfoSubscriptions = new ConcurrentHashMap<>();
  }

  @Override
  public Observable<OrderBook> getOrderBook(CurrencyPair currencyPair, Object... args) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getOrderBook().contains(currencyPair)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return orderbookSubscriptions.computeIfAbsent(currencyPair, this::initOrderBookIfAbsent);
  }

  @Override
  public Observable<Ticker> getTicker(CurrencyPair currencyPair, Object... args) {
    if (realtimeOrderBookTicker) {
      return getRawBookTicker(currencyPair).map(raw -> raw.toTicker(currencyPair));
    }
    return getRawTicker(currencyPair).map(raw -> BinanceAdapters.toTicker(raw, currencyPair));
  }

  @Override
  public Observable<Trade> getTrades(CurrencyPair currencyPair, Object... args) {
    return getRawTrades(currencyPair)
        .map(rawTrade -> BinanceStreamingAdapters.adaptRawTrade(rawTrade, currencyPair));
  }

  @Override
  public Observable<OrderBook> getOrderBook(Instrument instrument, Object... args) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getOrderBook().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return orderbookSubscriptions.computeIfAbsent(instrument, this::initOrderBookIfAbsent);
  }

  @Override
  public Observable<Ticker> getTicker(Instrument instrument, Object... args) {
    if (realtimeOrderBookTicker) {
      return getRawBookTicker(instrument).map(raw -> raw.toTicker(instrument));
    }
    return getRawTicker(instrument).map(raw -> BinanceAdapters.toTicker(raw, instrument));
  }

  @Override
  public Observable<Trade> getTrades(Instrument instrument, Object... args) {
    return getRawTrades(instrument)
        .map(rawTrade -> BinanceStreamingAdapters.adaptRawTrade(rawTrade, instrument));
  }

  @Override
  public Observable<FundingRate> getFundingRate(Instrument instrument, Object... args) {
    return rawFundingRate(instrument);
  }

  /** Periodic refresh: a failure is logged and the previous map is kept until the next tick. */
  void refreshFundingRateInfo() {
    try {
      updateFundingRateInfo();
    } catch (Exception e) {
      LOG.warn("Failed to refresh funding rate info, keeping the previous values", e);
    }
  }

  private void updateFundingRateInfo() {
    try {
      fundingRateInfoMap =
          marketDataService.getBinanceFundingRateInfo().stream()
              .collect(
                  Collectors.toMap(
                      BinanceFundingRateInfo::getSymbol,
                      BinanceFundingRateInfo::getFundingIntervalHours));
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
  }

  private Observable<OrderBook> initOrderBookIfAbsent(Instrument instrument) {
    orderBookRawUpdatesSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawOrderBookUpdates(instrument)));
    if (instrument instanceof FuturesContract) return createOrderBookFutureObservable(instrument);
    else return createOrderBookObservable(instrument);
  }

  public Observable<BinanceTicker24h> getRawTicker(Instrument instrument) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getTicker().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return tickerSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawTickerStream(instrument)).share());
  }

  public Observable<BinanceTicker24h> rollingWindow(
      Instrument instrument, KlineInterval windowSize) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getTicker().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    if (windowSize.equals(KlineInterval.h1)
        || windowSize.equals(KlineInterval.h4)
        || windowSize.equals(KlineInterval.d1)) {
      return rollingWindowTickerSubscriptions.computeIfAbsent(
          instrument,
          s -> triggerObservableBody(rollingWindowStream(instrument, windowSize)).share());
    } else {
      throw new UnsupportedOperationException("RollingWindow not supported for other window size!");
    }
  }

  public Observable<List<BinanceTicker24h>> allRollingWindow(KlineInterval windowSize) {
    if (!service.isLiveSubscriptionEnabled()) {
      throw new UpFrontSubscriptionRequiredException();
    }
    if (windowSize.equals(KlineInterval.h1)
        || windowSize.equals(KlineInterval.h4)
        || windowSize.equals(KlineInterval.d1)) {
      if (null != allRollingWindowTickerSubscriptions) {
        return allRollingWindowTickerSubscriptions.share();
      }
      allRollingWindowTickerSubscriptions =
          triggerObservableBody(allRollingWindowStream(windowSize)).share();
      return allRollingWindowTickerSubscriptions;
    } else {
      throw new UnsupportedOperationException("RollingWindow not supported for other window size!");
    }
  }

  public Observable<BinanceBookTicker> getRawBookTicker(Instrument instrument) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getTicker().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return bookTickerSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawBookTickerStream(instrument)).share());
  }

  public Observable<BinanceRawTrade> getRawTrades(Instrument instrument) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getTrades().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return tradeSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawTradeStream(instrument)).share());
  }

  public Observable<BinanceKline> getKlines(Instrument instrument, KlineInterval interval) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getKlineSubscription().contains(instrument, interval)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return klineSubscriptions
        .compute(
            instrument,
            (c, v) -> {
              Map<KlineInterval, Observable<BinanceKline>> intervalMap = createMapIfNull(v);

              intervalMap.computeIfAbsent(
                  interval, i -> triggerObservableBody(klinesStream(instrument, interval)).share());

              return intervalMap;
            })
        .get(interval);
  }

  private static <K, V> Map<K, V> createMapIfNull(Map<K, V> map) {
    return map == null ? new ConcurrentHashMap<>() : map;
  }

  private Observable<BinanceKline> klinesStream(Instrument instrument, KlineInterval interval) {
    return service
        .subscribeChannel(
            getChannelPrefix(instrument) + "@" + KLINE.getType() + "_" + interval.code())
        .map(
            it ->
                this.<KlineBinanceWebSocketTransaction>readTransaction(it, KLINE_TYPE, "kline")
                    .getData())
        .filter(
            data ->
                matchesInstrument(data.getSymbol(), instrument)
                    && data.getKlineInterval().equals(interval))
        .map(data -> data.toBinanceKline(instrument));
  }

  /**
   * Api to get binance incremental order book updates. As binance websocket provides only api to
   * get incremental updates {@link #getOrderBook(Instrument, Object...)} have to build book from
   * rest and websocket which leads to delay before the order book will be received by subscriber.
   * This api provides the ability to start receiving updates immediately. It is allowed to
   * subscribe to this api and {@link #getOrderBook(Instrument, Object...)} at the same time.
   */
  @Override
  public Observable<List<OrderBookUpdate>> getOrderBookUpdates(
      Instrument instrument, Object... args) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getOrderBook().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    return orderBookUpdatesSubscriptions.computeIfAbsent(
        instrument, this::initOrderBookUpdateIfAbsent);
  }

  private Observable<List<OrderBookUpdate>> initOrderBookUpdateIfAbsent(Instrument instrument) {
    orderBookRawUpdatesSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawOrderBookUpdates(instrument)));
    return createOrderBookUpdatesObservable(instrument);
  }

  private Observable<List<OrderBookUpdate>> createOrderBookUpdatesObservable(
      Instrument instrument) {
    return orderBookRawUpdatesSubscriptions
        .get(instrument)
        .flatMap(
            depthTransaction ->
                Observable.create(
                    emitter ->
                        emitter.onNext(
                            extractOrderBookUpdatesToArray(instrument, depthTransaction))));
  }

  private String channelFromCurrency(Instrument instrument, String subscriptionType) {
    String currency = getChannelPrefix(instrument);
    String currencyChannel = currency + "@" + subscriptionType;

    if (BinanceSubscriptionType.DEPTH.getType().equals(subscriptionType)) {
      return currencyChannel + orderBookUpdateFrequencyParameter;
    } else {
      return currencyChannel;
    }
  }

  private String getChannelPrefix(Instrument instrument) {
    return (instrument instanceof FuturesContract)
        ? ((FuturesContract) instrument).getCurrencyPair().toString().replace("/", "").toLowerCase()
        : instrument.toString().replace("/", "").toLowerCase();
  }

  /**
   * Compares raw symbols instead of mapping the symbol back to an instrument, so pairs missing from
   * the symbol mapping (e.g., listed after the exchange was initialized) are still matched.
   * Futures other than PERP are not matched, since their symbol and channel omit the prompt,
   * so they would receive data of the perpetual contract (BTCUSDT instead of BTCUSDT_250328).
   */
  private static boolean matchesInstrument(String symbol, Instrument instrument) {
    if (instrument instanceof FuturesContract
        && !"PERP".equals(((FuturesContract) instrument).getPrompt())) {
      return false;
    }
    return BinanceAdapters.toSymbol(instrument).equalsIgnoreCase(symbol);
  }

  /**
   * Registers subscriptions with the streaming service for the given products.
   *
   * <p>As we receive messages as soon as the connection is open, we need to register subscribers to
   * handle these before the first messages arrive.
   */
  public void openSubscriptions(
      ProductSubscription productSubscription, KlineSubscription klineSubscription) {
    klineSubscription.getKlines().forEach((this::initKlineSubscription));
    productSubscription.getTicker().forEach(this::initTickerSubscription);
    productSubscription.getOrderBook().forEach(this::initRawOrderBookUpdatesSubscription);
    productSubscription.getTrades().forEach(this::initTradeSubscription);
    productSubscription.getFundingRates().forEach(this::initFundingRateSubscription);
  }

  private void initKlineSubscription(Instrument instrument, Set<KlineInterval> klineIntervals) {
    klineSubscriptions.compute(
        instrument,
        (c, v) -> {
          Map<KlineInterval, Observable<BinanceKline>> intervalMap = createMapIfNull(v);
          klineIntervals.forEach(
              interval ->
                  intervalMap.put(
                      interval, triggerObservableBody(klinesStream(instrument, interval))));
          return intervalMap;
        });
  }

  /**
   * Live Unsubscription that should be called in the Observable.doOnDispose(). This is required to
   * stop receiving data from the stream. This method also clear the subscription from the
   * appropriate map.
   */
  public void unsubscribe(Instrument instrument, BinanceSubscriptionType subscriptionType) {
    if (subscriptionType == KLINE) {
      klineSubscriptions.computeIfPresent(
          instrument,
          (k, intervalMap) -> {
            intervalMap
                .keySet()
                .forEach(klineInterval -> unsubscribeKline(instrument, klineInterval));
            return null;
          });
    } else {
      unsubscribe(instrument, subscriptionType, null);
    }
  }

  public void unsubscribeKline(Instrument instrument, KlineInterval klineInterval) {
    unsubscribe(instrument, KLINE, klineInterval);
  }

  public void unsubscribeAllRollingWindow(KlineInterval klineInterval) {
    unsubscribe(null, TICKER_WINDOW, klineInterval);
  }

  private void unsubscribe(
      Instrument instrument,
      BinanceSubscriptionType subscriptionType,
      KlineInterval klineInterval) {

    if (!service.isLiveSubscriptionEnabled()) {
      throw new UnsupportedOperationException(
          "Unsubscribe not supported for Binance when live Subscription/Unsubscription is disabled. "
              + "Call BinanceStreamingExchange.enableLiveSubscription() to active it");
    }
    String channelId = getChannelId(instrument, subscriptionType, klineInterval);
    this.service.unsubscribeChannel(channelId);

    switch (subscriptionType) {
      case DEPTH:
        orderbookSubscriptions.remove(instrument);
        orderBookUpdatesSubscriptions.remove(instrument);
        orderBookRawUpdatesSubscriptions.remove(instrument);
        break;
      case TRADE:
        tradeSubscriptions.remove(instrument);
        break;
      case TICKER:
        tickerSubscriptions.remove(instrument);
        break;
      case TICKER_WINDOW:
        if (null == instrument) {
          allRollingWindowTickerSubscriptions = null;
        } else {
          rollingWindowTickerSubscriptions.remove(instrument);
        }
        break;
      case BOOK_TICKER:
        bookTickerSubscriptions.remove(instrument);
        break;
      case KLINE:
        klineSubscriptions.computeIfPresent(
            instrument,
            (k, intervalMap) -> {
              intervalMap.remove(klineInterval);
              return intervalMap;
            });
        break;
      default:
        throw new IllegalArgumentException(
            "Subscription type not supported to unsubscribe from stream");
    }
  }

  private String getChannelId(
      Instrument instrument,
      BinanceSubscriptionType subscriptionType,
      KlineInterval klineInterval) {
    if (instrument == null && subscriptionType == TICKER_WINDOW) {
      return "!" + subscriptionType.getType() + klineInterval.code() + "@arr";
    }
    return getChannelPrefix(instrument)
        + "@"
        + subscriptionType.getType()
        + (klineInterval != null ? "_" + klineInterval.code() : "");
  }

  private void initTradeSubscription(Instrument instrument) {
    tradeSubscriptions.put(instrument, triggerObservableBody(rawTradeStream(instrument)).share());
  }

  private void initTickerSubscription(Instrument instrument) {
    if (realtimeOrderBookTicker) {
      bookTickerSubscriptions.put(
          instrument, triggerObservableBody(rawBookTickerStream(instrument)).share());
    } else {
      tickerSubscriptions.put(
          instrument, triggerObservableBody(rawTickerStream(instrument)).share());
    }
  }

  private void initRawOrderBookUpdatesSubscription(Instrument instrument) {
    orderBookRawUpdatesSubscriptions.put(
        instrument, triggerObservableBody(rawOrderBookUpdates(instrument)));
  }

  private void initFundingRateSubscription(Instrument instrument) {
    rawFundingRate(instrument);
  }

  private Observable<FundingRate> rawFundingRate(Instrument instrument) {
    if (!service.isLiveSubscriptionEnabled()
        && !service.getProductSubscription().getFundingRates().contains(instrument)) {
      throw new UpFrontSubscriptionRequiredException();
    }
    try {
      initFundingRateInfoUpdate();
    } catch (Exception e) {
      // not cached, so that a later subscription retries the initialisation
      return Observable.error(e);
    }
    return fundingRateInfoSubscriptions.computeIfAbsent(
        instrument, s -> triggerObservableBody(rawFundingRateStream(instrument)).share());
  }

  private void initFundingRateInfoUpdate() {
    // init update info for funding rate interval
    synchronized (this) {
      if (fundingRateInfoUpdate == null) {
        // the first refresh must succeed before the hourly refresh is started
        updateFundingRateInfo();
        long currentTimeMillis = System.currentTimeMillis();
        long millisInHour = TimeUnit.HOURS.toMillis(1);
        long nextHourMillis = ((currentTimeMillis / millisInHour) + 1) * millisInHour;
        long delayToNextHour = nextHourMillis - currentTimeMillis;
        // run every hour, 1 second after new hour, and 5 seconds after new hour for backup
        fundingRateInfoUpdate =
            Observable.interval(delayToNextHour + 1000, millisInHour, TimeUnit.MILLISECONDS)
                .flatMap(
                    tick ->
                        Observable.just(tick, tick)
                            .delay(
                                i ->
                                    Objects.equals(i, tick)
                                        ? Observable.timer(0, TimeUnit.MILLISECONDS)
                                        : Observable.timer(4000, TimeUnit.MILLISECONDS)))
                .subscribe(x -> refreshFundingRateInfo());
      }
    }
  }

  private Observable<FundingRate> rawFundingRateStream(Instrument instrument) {
    try {
      return service
          .subscribeChannel(
              channelFromCurrency(instrument, BinanceSubscriptionType.FUNDING_RATES.getType()))
          .map(
              it ->
                  this.<FundingRateWebsocketTransaction>readTransaction(
                      it, FUNDING_RATE_TYPE, "funding rate"))
          .map(BinanceWebsocketTransaction::getData)
          .filter(data -> matchesInstrument(data.getSymbol(), instrument))
          .map(
              transaction ->
                  transaction.toFundingRate(
                      fundingRateInfoMap.getOrDefault(BinanceAdapters.toSymbol(instrument), 8),
                      instrument));
    } catch (Exception e) {
      return Observable.error(e);
    }
  }

  private Observable<BinanceTicker24h> rawTickerStream(Instrument instrument) {
    return service
        .subscribeChannel(channelFromCurrency(instrument, BinanceSubscriptionType.TICKER.getType()))
        .map(
            it ->
                this.<TickerBinanceWebsocketTransaction>readTransaction(it, TICKER_TYPE, "ticker"))
        .filter(transaction -> matchesInstrument(transaction.getData().getSymbol(), instrument))
        .map(transaction -> transaction.getData().getTicker());
  }

  private Observable<BinanceTicker24h> rollingWindowStream(
      Instrument instrument, KlineInterval windowSize) {
    return this.service
        .subscribeChannel(
            this.getChannelPrefix(instrument)
                + "@"
                + BinanceSubscriptionType.TICKER_WINDOW.getType()
                + windowSize.code(),
            new Object[0])
        .map(
            (it) ->
                this.<TickerBinanceWebsocketTransaction>readTransaction(it, TICKER_TYPE, "ticker"))
        .filter(transaction -> matchesInstrument(transaction.getData().getSymbol(), instrument))
        .map(transaction -> transaction.getData().getTicker());
  }

  private Observable<List<BinanceTicker24h>> allRollingWindowStream(KlineInterval windowSize) {
    return this.service
        .subscribeChannel(
            "!" + BinanceSubscriptionType.TICKER_WINDOW.getType() + windowSize.code() + "@arr",
            new Object[0])
        .map(
            (it) ->
                this.<List<TickerBinanceWebsocketTransaction>>readTransaction(
                    it, WINDOW_TICKER_TYPE, "ticker"))
        .map(
            transaction ->
                transaction.getData().stream()
                    .map(TickerBinanceWebsocketTransaction::getTicker)
                    .collect(Collectors.toList()));
  }

  private Observable<BinanceBookTicker> rawBookTickerStream(Instrument instrument) {
    return service
        .subscribeChannel(
            channelFromCurrency(instrument, BinanceSubscriptionType.BOOK_TICKER.getType()))
        .map(
            it ->
                this.<BookTickerBinanceWebSocketTransaction>readTransaction(
                    it, BOOK_TICKER_TYPE, "book ticker"))
        .filter(
            transaction ->
                matchesInstrument(transaction.getData().getTicker().getSymbol(), instrument))
        .map(transaction -> transaction.getData().getTicker());
  }

  private final class OrderbookSubscription {

    final Observable<DepthBinanceWebSocketTransaction> stream;
    final AtomicLong lastUpdateId = new AtomicLong();
    final AtomicLong snapshotLastUpdateId = new AtomicLong();
    OrderBook orderBook;

    private OrderbookSubscription(Observable<DepthBinanceWebSocketTransaction> stream) {
      this.stream = stream;
    }

    void invalidateSnapshot() {
      snapshotLastUpdateId.set(0);
    }

    void initSnapshotIfInvalid(Instrument instrument) {
      if (snapshotLastUpdateId.get() != 0) {
        return;
      }
      try {
        LOG.info("Fetching initial orderbook snapshot for {} ", instrument);
        onApiCall.run();
        fallbackOnApiCall.get().run();
        BinanceOrderbook book = fetchBinanceOrderBook(instrument);
        snapshotLastUpdateId.set(book.lastUpdateId);
        lastUpdateId.set(book.lastUpdateId);
        orderBook = BinanceMarketDataService.convertOrderBook(book, instrument);
      } catch (Exception e) {
        LOG.error("Failed to fetch initial order book for " + instrument, e);
        snapshotLastUpdateId.set(0);
        lastUpdateId.set(0);
        orderBook = null;
      }
    }
  }

  private Observable<DepthBinanceWebSocketTransaction> rawOrderBookUpdates(Instrument instrument) {
    return service
        .subscribeChannel(channelFromCurrency(instrument, BinanceSubscriptionType.DEPTH.getType()))
        .map(
            it ->
                this.<DepthBinanceWebSocketTransaction>readTransaction(
                    it, DEPTH_TYPE, "order book"))
        .map(BinanceWebsocketTransaction::getData)
        .filter(data -> matchesInstrument(data.getSymbol(), instrument));
  }

  private Observable<OrderBook> createOrderBookObservable(Instrument instrument) {
    // 1. Open a stream to wss://stream.binance.com:9443/ws/bnbbtc@depth
    // 2. Buffer the events you receive from the stream.
    OrderbookSubscription subscription =
        new OrderbookSubscription(orderBookRawUpdatesSubscriptions.get(instrument));

    return subscription
        .stream

        // 3. Get a depth snapshot from
        // https://www.binance.com/api/v1/depth?symbol=BNBBTC&limit=1000
        // (we do this if we don't already have one or we've invalidated a previous one)
        .doOnNext(transaction -> subscription.initSnapshotIfInvalid(instrument))

        // If we failed, don't return anything. Just keep trying until it works
        .filter(transaction -> subscription.snapshotLastUpdateId.get() > 0L)

        // 4. Drop any event where u is <= lastUpdateId in the snapshot
        .filter(depth -> depth.getLastUpdateId() > subscription.snapshotLastUpdateId.get())

        // 5. The first processed should have U <= lastUpdateId+1 AND u >= lastUpdateId+1, and
        // subsequent events would
        // normally have u == lastUpdateId + 1 which is stricter version of the above - let's be
        // more relaxed
        // each update has absolute numbers so even if there's an overlap it does no harm
        .filter(
            depth -> {
              long lastUpdateId = subscription.lastUpdateId.get();
              boolean result;
              if (lastUpdateId == 0L) {
                result = true;
              } else {
                result =
                    depth.getFirstUpdateId() <= lastUpdateId + 1
                        && depth.getLastUpdateId() >= lastUpdateId + 1;
              }
              if (result) {
                subscription.lastUpdateId.set(depth.getLastUpdateId());
              } else {
                // If not, we re-sync.  This will commonly occur a few times when starting up, since
                // given update ids 1,2,3,4,5,6,7,8,9, Binance may sometimes return a snapshot
                // as of 5, but update events covering 1-3, 4-6 and 7-9.  We can't apply the 4-6
                // update event without double-counting 5, and we can't apply the 7-9 update without
                // missing 6.  The only thing we can do is to keep requesting a fresh snapshot until
                // we get to a situation where the snapshot and an update event precisely line up.
                LOG.info(
                    "Orderbook snapshot for {} out of date (last={}, U={}, u={}). This is normal. Re-syncing.",
                    instrument,
                    lastUpdateId,
                    depth.getFirstUpdateId(),
                    depth.getLastUpdateId());
                subscription.invalidateSnapshot();
              }
              return result;
            })

        // 7. The data in each event is the absolute quantity for a price level
        // 8. If the quantity is 0, remove the price level
        // 9. Receiving an event that removes a price level that is not in your local order book can
        // happen and is normal.
        .map(
            depth -> {
              extractOrderBookUpdates(instrument, depth)
                  .forEach(it -> subscription.orderBook.update(it));
              return subscription.orderBook;
            })
        .share();
  }

  private Observable<BinanceRawTrade> rawTradeStream(Instrument instrument) {
    return service
        .subscribeChannel(channelFromCurrency(instrument, BinanceSubscriptionType.TRADE.getType()))
        .map(it -> this.<TradeBinanceWebsocketTransaction>readTransaction(it, TRADE_TYPE, "trade"))
        .filter(transaction -> matchesInstrument(transaction.getData().getSymbol(), instrument))
        .map(transaction -> transaction.getData().getRawTrade());
  }

  /**
   * Force observable to execute its body, this way we get `BinanceStreamingService` to register the
   * observables emitter ready for our message arrivals.
   */
  private <T> Observable<T> triggerObservableBody(Observable<T> observable) {
    Consumer<T> NOOP = whatever -> {};
    observable.subscribe(NOOP);
    return observable;
  }

  private <T> BinanceWebsocketTransaction<T> readTransaction(
      JsonNode node, JavaType type, String transactionType) {
    try {
      return mapper.readValue(mapper.treeAsTokens(node), type);
    } catch (IOException e) {
      throw new ExchangeException(
          String.format("Unable to parse %s transaction", transactionType), e);
    }
  }

  private Stream<OrderBookUpdate> extractOrderBookUpdates(
      Instrument instrument, DepthBinanceWebSocketTransaction depthTransaction) {
    BinanceOrderbook orderBookDiff = depthTransaction.getOrderBook();

    Stream<OrderBookUpdate> bidStream =
        orderBookDiff.bids.entrySet().stream()
            .map(
                entry ->
                    new OrderBookUpdate(
                        OrderType.BID,
                        entry.getValue(),
                        instrument,
                        entry.getKey(),
                        depthTransaction.getEventTime(),
                        entry.getValue()));

    Stream<OrderBookUpdate> askStream =
        orderBookDiff.asks.entrySet().stream()
            .map(
                entry ->
                    new OrderBookUpdate(
                        OrderType.ASK,
                        entry.getValue(),
                        instrument,
                        entry.getKey(),
                        depthTransaction.getEventTime(),
                        entry.getValue()));

    return Stream.concat(bidStream, askStream);
  }

  private List<OrderBookUpdate> extractOrderBookUpdatesToArray(
      Instrument instrument, DepthBinanceWebSocketTransaction depthTransaction) {
    BinanceOrderbook orderBookDiff = depthTransaction.getOrderBook();
    List<OrderBookUpdate> orderBookUpdates = new ArrayList<>();
    orderBookDiff.bids.forEach(
        (key, value) ->
            orderBookUpdates.add(
                new OrderBookUpdate(
                    OrderType.BID,
                    value,
                    instrument,
                    key,
                    depthTransaction.getEventTime(),
                    value)));

    orderBookDiff.asks.forEach(
        (key, value) ->
            orderBookUpdates.add(
                new OrderBookUpdate(
                    OrderType.ASK,
                    value,
                    instrument,
                    key,
                    depthTransaction.getEventTime(),
                    value)));
    return orderBookUpdates;
  }

  private <T> Observable<T> observableFromStream(Stream<T> stream) {
    return Observable.create(
        emitter -> {
          stream.forEach(emitter::onNext);
          emitter.onComplete();
        });
  }

  private static JavaType getTickerType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<BinanceWebsocketTransaction<TickerBinanceWebsocketTransaction>>() {});
  }

  private static JavaType getWindowTickerType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<
                BinanceWebsocketTransaction<List<TickerBinanceWebsocketTransaction>>>() {});
  }

  private static JavaType getBookTickerType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<
                BinanceWebsocketTransaction<BookTickerBinanceWebSocketTransaction>>() {});
  }

  private static JavaType getTradeType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<BinanceWebsocketTransaction<TradeBinanceWebsocketTransaction>>() {});
  }

  private static JavaType getDepthType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<BinanceWebsocketTransaction<DepthBinanceWebSocketTransaction>>() {});
  }

  private static JavaType getFundingRateType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<BinanceWebsocketTransaction<FundingRateWebsocketTransaction>>() {});
  }

  private static JavaType getKlineType() {
    return getObjectMapper()
        .getTypeFactory()
        .constructType(
            new TypeReference<BinanceWebsocketTransaction<KlineBinanceWebSocketTransaction>>() {});
  }

  /**
   * Encapsulates a state of the order book subscription, including the order book initial snapshot
   * and further updates with received deltas.
   *
   * <p>Related doc: <a
   * href="https://binance-docs.github.io/apidocs/spot/en/#diff-depth-stream">...</a>
   */
  @SuppressWarnings("Convert2MethodRef")
  private final class OrderBookFutureSubscription implements Disposable {

    private final Instrument instrument;
    private final Observable<DepthBinanceWebSocketTransaction> deltasObservable;

    private final Queue<DepthBinanceWebSocketTransaction> deltasBuffer = new LinkedList<>();
    private final BehaviorSubject<OrderBook> booksSubject = BehaviorSubject.create();

    private final CompositeDisposable disposables = new CompositeDisposable();

    /**
     * Helps to keep integrity of book snapshot which is initialized and patched on different
     * threads.
     */
    private final Object bookIntegrityMonitor = new Object();

    private OrderBook book;
    private long finalUpdateIdPrev = 0L;

    private OrderBookFutureSubscription(
        Observable<DepthBinanceWebSocketTransaction> deltasObservable, Instrument instrument) {
      this.deltasObservable = deltasObservable;
      this.instrument = instrument;
    }

    public Observable<OrderBook> connect() {
      if (isDisposed())
        throw new IllegalStateException(
            "Disposed before, use a new instance to connect next time.");

      disposables.add(asyncInitializeOrderBookSnapshot());

      deltasObservable
          .doOnNext(
              delta -> {
                synchronized (bookIntegrityMonitor) {
                  if (isBookInitialized()) {
                    if (!appendDelta(delta)) {
                      disposables.add(asyncInitializeOrderBookSnapshot());
                    }
                  } else {
                    bufferDelta(delta);
                  }
                }
              })
          .filter(delta -> isBookInitialized())
          .map(delta -> getBook())
          .doFinally(() -> dispose())
          .subscribe(booksSubject);

      return booksSubject.hide();
    }

    @Override
    public void dispose() {
      if (!isDisposed()) {
        booksSubject.onComplete();
        disposables.dispose();
      }
    }

    private void disposeWithError(Throwable error) {
      if (!isDisposed()) {
        booksSubject.onError(error);
        disposables.dispose();
      }
    }

    @Override
    public boolean isDisposed() {
      return booksSubject.hasComplete() || booksSubject.hasThrowable();
    }

    private boolean isBookInitialized() {
      synchronized (bookIntegrityMonitor) {
        return book != null;
      }
    }

    private OrderBook getBook() {
      synchronized (bookIntegrityMonitor) {
        return book;
      }
    }

    private void bufferDelta(DepthBinanceWebSocketTransaction delta) {
      synchronized (bookIntegrityMonitor) {
        deltasBuffer.add(delta);
      }
    }

    private Disposable asyncInitializeOrderBookSnapshot() {
      if (isBookInitialized()) {
        LOG.info("Orderbook snapshot for {} was initialized before. Re-syncing.", instrument);
        synchronized (bookIntegrityMonitor) {
          if (book != null) {
            book = null;
            deltasBuffer.clear();
            finalUpdateIdPrev = 0;
          }
        }
      }
      return deltasObservable
          .firstOrError()
          .observeOn(bookSnapshotsScheduler)
          .flatMap(delta -> fetchSingleBinanceOrderBookUpdatedAfter(delta))
          .subscribe(
              binanceBook -> {
                final OrderBook convertedBook =
                    BinanceMarketDataService.convertOrderBook(binanceBook, instrument);

                synchronized (bookIntegrityMonitor) {
                  book = convertedBook;
                  final List<DepthBinanceWebSocketTransaction> applicableBookPatches =
                      deltasBuffer.stream()
                          .filter(delta -> delta.getLastUpdateId() >= binanceBook.lastUpdateId)
                          .collect(Collectors.toList());
                  // Drop any event where u is < lastUpdateId in the snapshot.
                  deltasBuffer.clear();
                  // Update the book with all buffered deltas (as probably nobody would like to be
                  // notified with an already outdated snapshot).
                  for (DepthBinanceWebSocketTransaction applicableBookPatch :
                      applicableBookPatches) {
                    if (!appendDelta(applicableBookPatch)) {
                      disposables.add(asyncInitializeOrderBookSnapshot());
                    }
                  }
                }
              },
              error -> disposeWithError(error));
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean appendDelta(DepthBinanceWebSocketTransaction delta) {
      synchronized (bookIntegrityMonitor) {
        if (finalUpdateIdPrev != 0 && finalUpdateIdPrev != delta.getPu()) {
          return false;
        } else {
          finalUpdateIdPrev = delta.getLastUpdateId();
          // FIXME The underlying impl would be more optimal if LimitOrders were created directly.
          extractOrderBookUpdates(instrument, delta).forEach(update -> book.update(update));
        }
        return true;
      }
    }

    private Single<BinanceOrderbook> fetchSingleBinanceOrderBookUpdatedAfter(
        final DepthBinanceWebSocketTransaction delta) {
      return Single.fromCallable(
              () -> {
                BinanceOrderbook snapshot;
                int attemptNum = 0;
                do {
                  attemptNum++;
                  // Get a snapshot.
                  LOG.info(
                      "Fetching initial orderbook snapshot for {}, attempt #{}",
                      instrument,
                      attemptNum);
                  snapshot = fetchBinanceOrderBook(instrument);

                  // Repeat while the snapshot is older than the provided delta (Why? To ensure we
                  // have deltas old enough to be able to apply a chain of updates to the snapshot
                  // in order to bump it to the current state). If any repeats will be indeed
                  // necessary, it's recommended to update the implementation, give some initial
                  // delay, after subscribed for deltas, before asked for the snapshot first time.
                  // Was not required at the time of writing, but exchange behaviour can change over
                  // time.
                  LOG.info(
                      "initial book snapshot for {} (lastUpdateId={}, U={}, u={}).",
                      instrument,
                      snapshot.lastUpdateId,
                      delta.getFirstUpdateId(),
                      delta.getLastUpdateId());
                } while (snapshot.lastUpdateId < delta.getFirstUpdateId());
                return snapshot;
              })
          .doOnError(
              error -> LOG.error("Failed to fetch initial order book for " + instrument, error));
    }
  }

  private Observable<OrderBook> createOrderBookFutureObservable(Instrument currencyPair) {
    return new BinanceStreamingMarketDataService.OrderBookFutureSubscription(
            orderBookRawUpdatesSubscriptions.get(currencyPair), currencyPair)
        .connect();
  }

  private BinanceOrderbook fetchBinanceOrderBook(Instrument instrument)
      throws IOException, InterruptedException {
    try {
      return marketDataService.getBinanceOrderbookAllProducts(
          instrument, oderBookFetchLimitParameter);
    } catch (BinanceException e) {
      if (BinanceErrorAdapter.adapt(e) instanceof RateLimitExceededException) {
        if (fallenBack.compareAndSet(false, true)) {
          LOG.error(
              "API Rate limit was hit when fetching Binance order book snapshot. Provide a \n"
                  + "rate limiter. Resilience4j (already on the classpath) provides a RateLimiter\n"
                  + "class which is effective for this purpose. Example:\n"
                  + "\n"
                  + "  exchangeSpecification.setExchangeSpecificParametersItem(\n"
                  + "      info.bitrich.xchangestream.util.Events.BEFORE_API_CALL_HANDLER,\n"
                  + "      () -> RateLimiter.waitForPermission(rateLimiter))\n"
                  + "\n"
                  + "Pausing for 15sec and falling back to one call per three seconds, but you\n"
                  + "will get more optimal performance by handling your own rate limiting.");
          RateLimiter rateLimiter =
              RateLimiter.of(
                  "binance-book-snapshot-fallback",
                  RateLimiterConfig.custom()
                      .limitForPeriod(1)
                      .limitRefreshPeriod(Duration.ofSeconds(3))
                      .timeoutDuration(Duration.ofMinutes(1))
                      .build());
          fallbackOnApiCall.set(() -> RateLimiter.waitForPermission(rateLimiter));
          Thread.sleep(15000);
        }
      }
      throw e;
    }
  }
}
