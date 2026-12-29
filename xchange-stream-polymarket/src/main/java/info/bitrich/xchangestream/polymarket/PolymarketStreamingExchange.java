package info.bitrich.xchangestream.polymarket;

import info.bitrich.xchangestream.core.ProductSubscription;
import info.bitrich.xchangestream.core.StreamingExchange;
import info.bitrich.xchangestream.core.StreamingMarketDataService;
import io.reactivex.rxjava3.core.Completable;
import org.knowm.xchange.polymarket.PolymarketExchange;

/**
 * Streaming extension of {@link PolymarketExchange}: market data (order books) over the public
 * market WebSocket channel.
 */
public class PolymarketStreamingExchange extends PolymarketExchange implements StreamingExchange {

  public static final String WS_URL = "wss://ws-subscriptions-clob.polymarket.com/ws/market";

  private PolymarketStreamingService streamingService;
  private PolymarketStreamingMarketDataService streamingMarketDataService;

  @Override
  public Completable connect(ProductSubscription... args) {
    streamingService = new PolymarketStreamingService(WS_URL);
    applyStreamingSpecification(getExchangeSpecification(), streamingService);
    streamingMarketDataService = new PolymarketStreamingMarketDataService(streamingService, this);
    return streamingService.connect();
  }

  @Override
  public Completable disconnect() {
    Completable disconnect =
        streamingService == null ? Completable.complete() : streamingService.disconnect();
    streamingService = null;
    streamingMarketDataService = null;
    return disconnect;
  }

  @Override
  public boolean isAlive() {
    return streamingService != null && streamingService.isSocketOpen();
  }

  @Override
  public StreamingMarketDataService getStreamingMarketDataService() {
    return streamingMarketDataService;
  }

  @Override
  public void useCompressedMessages(boolean compressedMessages) {
    if (streamingService != null) {
      streamingService.useCompressedMessages(compressedMessages);
    }
  }
}
