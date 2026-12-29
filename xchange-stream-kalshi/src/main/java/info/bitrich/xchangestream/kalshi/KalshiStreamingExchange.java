package info.bitrich.xchangestream.kalshi;

import info.bitrich.xchangestream.core.ProductSubscription;
import info.bitrich.xchangestream.core.StreamingExchange;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Observable;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.kalshi.service.KalshiDigest;

/**
 * Streaming exchange adapter for the Kalshi prediction market websocket API.
 *
 * <p>Kalshi requires authentication for the websocket connection itself, even for market data
 * channels, so both {@code apiKey} and {@code secretKey} must be configured. The upgrade request is
 * signed with the same RSA-PSS scheme as REST requests, using a timestamp calibrated against
 * Kalshi's server clock.
 */
public class KalshiStreamingExchange extends KalshiExchange implements StreamingExchange {

  private static final String API_URI = "wss://api.elections.kalshi.com/trade-api/ws/v2";

  private KalshiStreamingService streamingService;
  private KalshiStreamingMarketDataService streamingMarketDataService;

  @Override
  protected void initServices() {
    super.initServices();

    String apiUri =
        exchangeSpecification.getOverrideWebsocketApiUri() != null
            ? exchangeSpecification.getOverrideWebsocketApiUri()
            : API_URI;
    this.streamingService =
        new KalshiStreamingService(
            apiUri,
            exchangeSpecification.getApiKey(),
            KalshiDigest.createInstance(exchangeSpecification.getSecretKey()),
            getClockSync());
    applyStreamingSpecification(getExchangeSpecification(), streamingService);
    this.streamingMarketDataService = new KalshiStreamingMarketDataService(streamingService);
  }

  @Override
  public Completable connect(ProductSubscription... args) {
    return streamingService.connect();
  }

  @Override
  public Completable disconnect() {
    return streamingService.disconnect();
  }

  @Override
  public boolean isAlive() {
    return streamingService.isSocketOpen();
  }

  @Override
  public Observable<Throwable> reconnectFailure() {
    return streamingService.subscribeReconnectFailure();
  }

  @Override
  public Observable<Object> connectionSuccess() {
    return streamingService.subscribeConnectionSuccess();
  }

  @Override
  public KalshiStreamingMarketDataService getStreamingMarketDataService() {
    return streamingMarketDataService;
  }

  @Override
  public void useCompressedMessages(boolean compressedMessages) {
    streamingService.useCompressedMessages(compressedMessages);
  }
}
