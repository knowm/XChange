package info.bitrich.xchangestream.kalshi;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.core.StreamingMarketDataService;
import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookDeltaMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiOrderbookSnapshotMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiTickerMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiTradeMessage;
import info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper;
import io.reactivex.rxjava3.core.Observable;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.kalshi.KalshiAdapters;

public class KalshiStreamingMarketDataService implements StreamingMarketDataService {

  private static final String MESSAGE_TYPE_ORDERBOOK_SNAPSHOT = "orderbook_snapshot";
  private static final String MESSAGE_TYPE_ORDERBOOK_DELTA = "orderbook_delta";

  private final KalshiStreamingService service;
  private final ObjectMapper mapper = StreamingObjectMapperHelper.getObjectMapper();

  public KalshiStreamingMarketDataService(KalshiStreamingService service) {
    this.service = service;
  }

  @Override
  public Observable<OrderBook> getOrderBook(CurrencyPair currencyPair, Object... args) {
    return getOrderBook((Instrument) currencyPair, args);
  }

  @Override
  public Observable<OrderBook> getOrderBook(Instrument instrument, Object... args) {
    String channelName = channelName(KalshiStreamingService.CHANNEL_ORDERBOOK_DELTA, instrument);
    return Observable.defer(
        () -> {
          KalshiStreamingOrderBook orderBook = new KalshiStreamingOrderBook(instrument);
          return service
              .subscribeChannel(channelName)
              .doOnNext(
                  message -> {
                    String type = message.path("type").asText();
                    if (MESSAGE_TYPE_ORDERBOOK_SNAPSHOT.equals(type)) {
                      orderBook.applySnapshot(
                          mapper.treeToValue(
                              message.path("msg"), KalshiOrderbookSnapshotMessage.class));
                    } else if (MESSAGE_TYPE_ORDERBOOK_DELTA.equals(type)) {
                      orderBook.applyDelta(
                          mapper.treeToValue(
                              message.path("msg"), KalshiOrderbookDeltaMessage.class));
                    }
                  })
              .filter(message -> orderBook.isInitialized())
              .map(message -> orderBook.toOrderBook());
        });
  }

  @Override
  public Observable<Ticker> getTicker(CurrencyPair currencyPair, Object... args) {
    return getTicker((Instrument) currencyPair, args);
  }

  @Override
  public Observable<Ticker> getTicker(Instrument instrument, Object... args) {
    return service
        .subscribeChannel(channelName(KalshiStreamingService.CHANNEL_TICKER, instrument))
        .map(message -> mapper.treeToValue(message.path("msg"), KalshiTickerMessage.class))
        .map(message -> KalshiStreamingAdapters.adaptTicker(message, instrument));
  }

  @Override
  public Observable<Trade> getTrades(CurrencyPair currencyPair, Object... args) {
    return getTrades((Instrument) currencyPair, args);
  }

  @Override
  public Observable<Trade> getTrades(Instrument instrument, Object... args) {
    return service
        .subscribeChannel(channelName(KalshiStreamingService.CHANNEL_TRADE, instrument))
        .map(message -> mapper.treeToValue(message.path("msg"), KalshiTradeMessage.class))
        .map(message -> KalshiStreamingAdapters.adaptTrade(message, instrument));
  }

  private static String channelName(String channel, Instrument instrument) {
    return channel + ":" + KalshiAdapters.adaptMarketTicker(instrument);
  }
}
