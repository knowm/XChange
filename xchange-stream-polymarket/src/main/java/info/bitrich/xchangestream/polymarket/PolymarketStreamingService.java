package info.bitrich.xchangestream.polymarket;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import info.bitrich.xchangestream.service.netty.JsonNettyStreamingService;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * WebSocket client for the Polymarket market channel ({@code
 * wss://ws-subscriptions-clob.polymarket.com/ws/market}).
 *
 * <p>A channel name is a CLOB token id. The market channel takes its asset id list in a single
 * subscription message per connection, so subscriptions are debounced into one batched message;
 * when the desired set changes after a subscription is already active, the service reconnects and
 * resubscribes with the new set.
 *
 * <p>The server expects an application-level {@code PING} text frame every few seconds and answers
 * {@code PONG}; this is in addition to the protocol-level ping handled by Netty.
 */
public class PolymarketStreamingService extends JsonNettyStreamingService {

  private static final Logger LOG = LoggerFactory.getLogger(PolymarketStreamingService.class);

  private static final int HEARTBEAT_INTERVAL_SECONDS = 10;
  private static final long SUBSCRIPTION_DEBOUNCE_MILLIS = 500;

  private final Set<String> subscribedAssetIds = ConcurrentHashMap.newKeySet();
  private final Set<String> activeSubscribedAssetIds = new HashSet<>();
  private final Object subscriptionLock = new Object();
  private Disposable batchDisposable;
  private boolean reconnecting;
  private volatile Disposable heartbeatDisposable;

  public PolymarketStreamingService(String apiUrl) {
    super(apiUrl, Integer.MAX_VALUE, Duration.ofSeconds(10), Duration.ofSeconds(8), 20);
    // Fires on the initial connect and on every automatic reconnect, so the subscription state
    // and heartbeat are reset through the base class's reconnect path as well.
    subscribeConnectionSuccess()
        .subscribe(
            ignored -> {
              synchronized (subscriptionLock) {
                activeSubscribedAssetIds.clear();
                reconnecting = false;
              }
              startHeartbeat();
            });
  }

  @Override
  public Observable<JsonNode> subscribeChannel(String channelName, Object... args) {
    final String subscriptionUniqueId = getSubscriptionUniqueId(channelName, args);
    return Observable.<JsonNode>create(
            emitter -> {
              if (!isSocketOpen()) {
                emitter.onError(
                    new info.bitrich.xchangestream.service.exception.NotConnectedException());
                return;
              }
              channels.computeIfAbsent(
                  subscriptionUniqueId,
                  cid -> {
                    Subscription subscription = new Subscription(emitter, channelName, args);
                    synchronized (subscriptionLock) {
                      subscribedAssetIds.add(channelName);
                      scheduleBatchSubscription();
                    }
                    return subscription;
                  });
            })
        .doOnDispose(
            () -> {
              if (channels.remove(subscriptionUniqueId) != null) {
                synchronized (subscriptionLock) {
                  subscribedAssetIds.remove(channelName);
                  scheduleBatchSubscription();
                }
              }
            })
        .share();
  }

  @Override
  public void resubscribeChannels() {
    synchronized (subscriptionLock) {
      subscribedAssetIds.clear();
      channels.values().forEach(sub -> subscribedAssetIds.add(sub.getChannelName()));
      scheduleBatchSubscription();
    }
  }

  private void scheduleBatchSubscription() {
    synchronized (subscriptionLock) {
      if (batchDisposable != null && !batchDisposable.isDisposed()) {
        batchDisposable.dispose();
      }
      batchDisposable =
          Observable.timer(SUBSCRIPTION_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS)
              .subscribe(
                  ignored -> sendBatchSubscription(),
                  throwable -> LOG.error("Polymarket batch subscription timer failed", throwable));
    }
  }

  private void sendBatchSubscription() {
    synchronized (subscriptionLock) {
      if (!isSocketOpen()) {
        LOG.debug("Polymarket WebSocket not open; deferring batch subscription");
        return;
      }
      if (reconnecting) {
        return;
      }
      List<String> assetIds = new ArrayList<>(subscribedAssetIds);
      if (assetIds.isEmpty()) {
        return;
      }
      // The market channel accepts one subscription message per connection; changing the set
      // afterwards requires a reconnect.
      boolean needsReconnect =
          !activeSubscribedAssetIds.isEmpty()
              && !subscribedAssetIds.equals(activeSubscribedAssetIds);
      if (needsReconnect) {
        reconnecting = true;
        reconnectForNewSubscriptions();
        return;
      }
      try {
        sendMessage(
            objectMapper.writeValueAsString(new PolymarketSubscriptionMessage(assetIds, "market")));
        activeSubscribedAssetIds.clear();
        activeSubscribedAssetIds.addAll(subscribedAssetIds);
        LOG.debug("Subscribed to {} Polymarket asset ids", assetIds.size());
      } catch (Exception e) {
        LOG.error("Failed to send Polymarket batch subscription", e);
      }
    }
  }

  private void reconnectForNewSubscriptions() {
    LOG.debug(
        "Reconnecting Polymarket WebSocket to change subscriptions to {}", subscribedAssetIds);
    disconnect()
        .subscribe(
            () ->
                connect()
                    .subscribe(
                        () -> {
                          synchronized (subscriptionLock) {
                            reconnecting = false;
                          }
                        },
                        error -> {
                          LOG.error("Failed to reconnect Polymarket WebSocket", error);
                          synchronized (subscriptionLock) {
                            reconnecting = false;
                            scheduleBatchSubscription();
                          }
                        }),
            error -> {
              LOG.error("Failed to disconnect Polymarket WebSocket", error);
              synchronized (subscriptionLock) {
                reconnecting = false;
                scheduleBatchSubscription();
              }
            });
  }

  /**
   * Stops the heartbeat before disconnecting, and preserves the subscription registry across the
   * disconnect/connect cycle used to change the subscribed asset id set.
   */
  @Override
  public Completable disconnect() {
    stopHeartbeat();
    final Map<String, Subscription> savedChannels = new HashMap<>(channels);
    return super.disconnect().doOnComplete(() -> channels.putAll(savedChannels));
  }

  private synchronized void startHeartbeat() {
    stopHeartbeat();
    heartbeatDisposable =
        Observable.interval(
                HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS)
            .subscribe(
                tick -> {
                  try {
                    sendMessage("PING");
                  } catch (Exception e) {
                    LOG.warn("Failed to send Polymarket heartbeat: {}", e.getMessage());
                  }
                },
                error -> LOG.warn("Polymarket heartbeat timer failed: {}", error.getMessage()));
  }

  private synchronized void stopHeartbeat() {
    if (heartbeatDisposable != null && !heartbeatDisposable.isDisposed()) {
      heartbeatDisposable.dispose();
      heartbeatDisposable = null;
    }
  }

  @Override
  public void messageHandler(String message) {
    // Heartbeats are plain text frames, not JSON.
    if ("PONG".equals(message)) {
      return;
    }
    if ("PING".equals(message)) {
      try {
        sendMessage("PONG");
      } catch (Exception e) {
        LOG.warn("Failed to answer Polymarket ping: {}", e.getMessage());
      }
      return;
    }
    super.messageHandler(message);
  }

  @Override
  protected void handleMessage(JsonNode message) {
    // A price_change event can carry entries for several asset ids; route it to each of them.
    if ("price_change".equals(message.path("event_type").asText())
        && message.path("price_changes").isArray()) {
      Set<String> assetIds = new HashSet<>();
      for (JsonNode change : message.get("price_changes")) {
        if (change.hasNonNull("asset_id")) {
          assetIds.add(change.get("asset_id").asText());
        }
      }
      if (!assetIds.isEmpty()) {
        assetIds.forEach(assetId -> handleChannelMessage(assetId, message));
        return;
      }
    }
    super.handleMessage(message);
  }

  @Override
  protected String getChannelNameFromMessage(JsonNode message) throws IOException {
    if (message.isArray() && !message.isEmpty()) {
      message = message.get(0);
    }
    if (message.hasNonNull("asset_id")) {
      return message.get("asset_id").asText();
    }
    JsonNode priceChanges = message.path("price_changes");
    if (priceChanges.isArray() && !priceChanges.isEmpty()) {
      return priceChanges.get(0).path("asset_id").asText();
    }
    throw new IOException("Polymarket message carries no asset_id: " + message);
  }

  @Override
  public String getSubscribeMessage(String channelName, Object... args) throws IOException {
    // Unused: subscribeChannel is overridden to batch subscriptions instead.
    return objectMapper.writeValueAsString(
        new PolymarketSubscriptionMessage(List.of(channelName), "market"));
  }

  @Override
  public String getUnsubscribeMessage(String channelName, Object... args) {
    // The market channel has no unsubscribe message; the set is changed by reconnecting.
    return null;
  }

  static final class PolymarketSubscriptionMessage {

    @JsonProperty("assets_ids")
    private final List<String> assetsIds;

    @JsonProperty("type")
    private final String type;

    /** Opts into the batched price_change payload that carries an asset id per entry. */
    @JsonProperty("custom_feature_enabled")
    private final boolean customFeatureEnabled = true;

    PolymarketSubscriptionMessage(List<String> assetsIds, String type) {
      this.assetsIds = assetsIds;
      this.type = type;
    }

    public List<String> getAssetsIds() {
      return assetsIds;
    }

    public String getType() {
      return type;
    }

    public boolean isCustomFeatureEnabled() {
      return customFeatureEnabled;
    }
  }
}
