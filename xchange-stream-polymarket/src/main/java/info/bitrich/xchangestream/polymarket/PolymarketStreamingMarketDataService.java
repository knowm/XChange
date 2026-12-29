package info.bitrich.xchangestream.polymarket;

import info.bitrich.xchangestream.core.StreamingMarketDataService;
import io.reactivex.rxjava3.core.Observable;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.polymarket.PolymarketExchange;

public class PolymarketStreamingMarketDataService implements StreamingMarketDataService {

  private final PolymarketStreamingService streamingService;
  private final PolymarketExchange exchange;

  public PolymarketStreamingMarketDataService(
      PolymarketStreamingService streamingService, PolymarketExchange exchange) {
    this.streamingService = streamingService;
    this.exchange = exchange;
  }

  @Override
  public Observable<OrderBook> getOrderBook(CurrencyPair currencyPair, Object... args) {
    return getOrderBook((Instrument) currencyPair, args);
  }

  /**
   * Streams the order book of one outcome token, rebuilt locally from the market channel's book
   * snapshots and price_change deltas. The CLOB token id is taken from {@code args[0]} when given,
   * otherwise resolved from the instrument via {@link PolymarketExchange#getTokenId(Instrument)}.
   */
  @Override
  public Observable<OrderBook> getOrderBook(Instrument instrument, Object... args) {
    String tokenId =
        args != null && args.length > 0 && args[0] instanceof String
            ? (String) args[0]
            : exchange.getTokenId(instrument);
    return Observable.defer(
        () -> {
          PolymarketOrderBookState state = new PolymarketOrderBookState(tokenId);
          return streamingService
              .subscribeChannel(tokenId)
              .map(
                  message -> {
                    state.apply(message);
                    return state;
                  })
              .filter(book -> !book.isEmpty())
              .map(book -> book.toOrderBook(instrument));
        });
  }
}
