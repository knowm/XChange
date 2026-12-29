package info.bitrich.xchangestream.kalshi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import info.bitrich.xchangestream.service.netty.JsonNettyStreamingService;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.kalshi.KalshiAuthenticated;
import org.knowm.xchange.kalshi.service.KalshiClockSync;
import org.knowm.xchange.kalshi.service.KalshiDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Netty streaming service for the Kalshi websocket API v2.
 *
 * <p>Channel names used with {@link #subscribeChannel(String, Object...)} are of the form {@code
 * <channel>:<marketTicker>}, for example {@code orderbook_delta:KXHIGHNY-24DEC31-T60}. Kalshi
 * acknowledges subscriptions with a {@code subscribed} message carrying a subscription id (sid),
 * which this service tracks so it can unsubscribe by sid when a channel is disposed.
 */
public class KalshiStreamingService extends JsonNettyStreamingService {

  public static final String CHANNEL_ORDERBOOK_DELTA = "orderbook_delta";
  public static final String CHANNEL_TICKER = "ticker";
  public static final String CHANNEL_TRADE = "trade";

  private static final Logger LOG = LoggerFactory.getLogger(KalshiStreamingService.class);

  private static final String MESSAGE_TYPE_ORDERBOOK_SNAPSHOT = "orderbook_snapshot";
  private static final String MESSAGE_TYPE_SUBSCRIBED = "subscribed";
  private static final String MESSAGE_TYPE_UNSUBSCRIBED = "unsubscribed";
  private static final String MESSAGE_TYPE_ERROR = "error";

  private final String apiKey;
  private final KalshiDigest signatureCreator;
  private final KalshiClockSync clockSync;
  private final String signaturePath;

  private final AtomicInteger requestId = new AtomicInteger(1);
  private final Map<Integer, String> pendingSubscriptions = new ConcurrentHashMap<>();
  private final Map<String, Integer> subscriptionIds = new ConcurrentHashMap<>();

  public KalshiStreamingService(
      String apiUrl, String apiKey, KalshiDigest signatureCreator, KalshiClockSync clockSync) {
    super(apiUrl);
    this.apiKey = apiKey;
    this.signatureCreator = signatureCreator;
    this.clockSync = clockSync;
    this.signaturePath = URI.create(apiUrl).getPath();
  }

  @Override
  protected DefaultHttpHeaders getCustomHeaders() {
    if (apiKey == null || signatureCreator == null) {
      throw new ExchangeSecurityException(
          "The Kalshi websocket requires an apiKey (API key id) and secretKey (RSA private key)");
    }
    DefaultHttpHeaders headers = super.getCustomHeaders();
    String timestamp = String.valueOf(clockSync.currentTimeMillis());
    headers.add(KalshiAuthenticated.ACCESS_KEY, apiKey);
    headers.add(
        KalshiAuthenticated.ACCESS_SIGNATURE,
        signatureCreator.sign(timestamp + "GET" + signaturePath));
    headers.add(KalshiAuthenticated.ACCESS_TIMESTAMP, timestamp);
    return headers;
  }

  @Override
  protected String getChannelNameFromMessage(JsonNode message) {
    String type = message.path("type").asText();
    String channel = MESSAGE_TYPE_ORDERBOOK_SNAPSHOT.equals(type) ? CHANNEL_ORDERBOOK_DELTA : type;
    JsonNode marketTicker = message.path("msg").path("market_ticker");
    return marketTicker.isMissingNode() ? channel : channel + ":" + marketTicker.asText();
  }

  @Override
  public String getSubscribeMessage(String channelName, Object... args) throws IOException {
    int separator = channelName.indexOf(':');
    String channel = separator < 0 ? channelName : channelName.substring(0, separator);
    String marketTicker = separator < 0 ? null : channelName.substring(separator + 1);

    int id = requestId.getAndIncrement();
    pendingSubscriptions.put(id, channelName);

    ObjectNode params = objectMapper.createObjectNode();
    params.putArray("channels").add(channel);
    if (marketTicker != null) {
      params.put("market_ticker", marketTicker);
    }
    ObjectNode command = objectMapper.createObjectNode();
    command.put("id", id);
    command.put("cmd", "subscribe");
    command.set("params", params);
    return objectMapper.writeValueAsString(command);
  }

  @Override
  public String getUnsubscribeMessage(String channelName, Object... args) throws IOException {
    Integer sid = subscriptionIds.remove(channelName);
    if (sid == null) {
      return null;
    }
    ObjectNode params = objectMapper.createObjectNode();
    params.putArray("sids").add(sid);
    ObjectNode command = objectMapper.createObjectNode();
    command.put("id", requestId.getAndIncrement());
    command.put("cmd", "unsubscribe");
    command.set("params", params);
    return objectMapper.writeValueAsString(command);
  }

  @Override
  protected void handleMessage(JsonNode message) {
    switch (message.path("type").asText()) {
      case MESSAGE_TYPE_SUBSCRIBED:
        String channelName = pendingSubscriptions.remove(message.path("id").asInt());
        if (channelName != null) {
          subscriptionIds.put(channelName, message.path("msg").path("sid").asInt());
        }
        break;
      case MESSAGE_TYPE_UNSUBSCRIBED:
        break;
      case MESSAGE_TYPE_ERROR:
        LOG.error("Kalshi websocket error: {}", message);
        break;
      default:
        super.handleMessage(message);
    }
  }
}
