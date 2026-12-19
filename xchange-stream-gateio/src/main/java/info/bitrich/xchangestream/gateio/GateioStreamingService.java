package info.bitrich.xchangestream.gateio;

import static info.bitrich.xchangestream.core.StreamingExchange.*;
import static info.bitrich.xchangestream.gateio.dto.Event.SUBSCRIBE;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.config.IdGenerator;
import info.bitrich.xchangestream.gateio.dto.Event;
import info.bitrich.xchangestream.gateio.dto.request.GateioWsRequest;
import info.bitrich.xchangestream.gateio.dto.request.GateioWsRequest.AuthInfo;
import info.bitrich.xchangestream.gateio.dto.request.payload.*;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import info.bitrich.xchangestream.gateio.dto.response.balance.GateioMultipleSpotBalanceNotification;
import info.bitrich.xchangestream.gateio.dto.response.funding.GateioMultipleTickerAndFundingNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioMultipleOrderFuturesNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioMultipleOrderSpotNotification;
import info.bitrich.xchangestream.gateio.dto.response.position.GateioMultipleFuturesPositionNotification;
import info.bitrich.xchangestream.gateio.dto.response.position.GateioSingleFuturesPositionNotification;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.GateioMultipleUserTradeNotification;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.GateioSingleUserTradeNotification;
import info.bitrich.xchangestream.service.netty.NettyStreamingService;
import info.bitrich.xchangestream.service.netty.WebSocketClientCompressionAllowClientNoContextAndServerNoContextHandler;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.websocketx.extensions.WebSocketClientExtensionHandler;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.CompletableSource;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.Validate;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.gateio.config.converter.StringToCurrencyPairConverter;
import org.knowm.xchange.instrument.Instrument;

@Slf4j
public class GateioStreamingService extends NettyStreamingService<GateioWsNotification> {

  private static final String USERTRADES_BROADCAST_CHANNEL_NAME =
      Config.SPOT_USER_TRADES_CHANNEL + Config.CHANNEL_NAME_DELIMITER + "null";

  private final Map<String, Observable<GateioWsNotification>> subscriptions =
      new ConcurrentHashMap<>();

  private final ObjectMapper objectMapper = Config.getInstance().getObjectMapper();

  private final String apiKey;

  private final GateioStreamingAuthHelper gateioStreamingAuthHelper;
  private Disposable pingPongSubscription;
  private final Observable<Long> pingPongSrc = Observable.interval(5, 15, TimeUnit.SECONDS);
  private boolean isFuturesEnabled;

  @Override
  public Completable connect() {
    Completable conn = super.connect();
    return conn.andThen(
        (CompletableSource)
            (completable) -> {
              pingPongDisconnectIfConnected();
              pingPongSubscription =
                  pingPongSrc.subscribe(
                      o -> {
                        if (isFuturesEnabled)
                          sendMessage(
                              ("{\"time\" : "
                                  + System.currentTimeMillis() / 1000
                                  + ", \"channel\" : \"futures.ping\"}"));
                        else {
                          sendMessage(
                              ("{\"time\" : "
                                  + System.currentTimeMillis() / 1000
                                  + ", \"channel\" : \"spot.ping\"}"));
                        }
                      });
              completable.onComplete();
            });
  }

  public GateioStreamingService(
      String apiUri,
      String apiKey,
      String apiSecret,
      ExchangeSpecification exchangeSpecification,
      boolean isFuturesEnabled) {
    super(
        apiUri,
        Integer.MAX_VALUE,
        (Duration) exchangeSpecification.getExchangeSpecificParametersItem(WS_CONNECTION_TIMEOUT),
        (Duration) exchangeSpecification.getExchangeSpecificParametersItem(WS_RETRY_DURATION),
        (Integer) exchangeSpecification.getExchangeSpecificParametersItem(WS_IDLE_TIMEOUT));
    this.apiKey = apiKey;
    this.gateioStreamingAuthHelper = new GateioStreamingAuthHelper(apiSecret);
    this.isFuturesEnabled = isFuturesEnabled;
  }

  @Override
  protected String getChannelNameFromMessage(GateioWsNotification message) {

    return message.getUniqueChannelName();
  }

  @Override
  public String getSubscriptionUniqueId(String channelName, Object... args) {
    final Instrument instrument =
        (args.length > 0 && args[0] instanceof Instrument) ? ((Instrument) args[0]) : null;
    if (instrument != null)
      return String.format("%s%s%s", channelName, Config.CHANNEL_NAME_DELIMITER, instrument);
    else return channelName;
  }

  @Override
  public Observable<GateioWsNotification> subscribeChannel(String channelName, Object... args) {
    String uniqueChannelName = getSubscriptionUniqueId(channelName, args);

    // Example channel name key: spot.order_book-BTC/USDT
    if (!channels.containsKey(uniqueChannelName) && !subscriptions.containsKey(uniqueChannelName)) {

      // subscribe, and forget the cached stream once it terminates so that a later request for the
      // same channel can subscribe again instead of reusing a failed stream
      Observable<GateioWsNotification> observable =
          super.subscribeChannel(channelName, args)
              .doOnError(throwable -> subscriptions.remove(uniqueChannelName));

      // cache channel subscribtion
      subscriptions.put(uniqueChannelName, observable);
    }

    return subscriptions.get(uniqueChannelName);
  }

  /**
   * Returns a JSON String containing the subscription message.
   *
   * @param uniqueChannelName e.g. spot.order_book-BTC/USDT
   * @param args CurrencyPair to subscribe and additional channel-specific arguments
   * @return subscription message
   */
  @Override
  public String getSubscribeMessage(String uniqueChannelName, Object... args) throws IOException {
    String generalChannelName = uniqueChannelName.split(Config.CHANNEL_NAME_DELIMITER)[0];
    GateioWsRequest request = getWsRequest(generalChannelName, SUBSCRIBE, args);
    return objectMapper.writeValueAsString(request);
  }

  private GateioWsRequest getWsRequest(String channelName, Event event, Object... args) {
    // create request common part

    GateioWsRequest request =
        GateioWsRequest.builder()
            .id(IdGenerator.getInstance().requestIdRandom())
            .channel(channelName)
            .event(event)
            .time(Instant.now(Config.getInstance().getClock()))
            .build();

    // create channel specific payload
    Object payload;
    switch (channelName) {
      // channels require only currency pair in payload
      case Config.SPOT_TICKERS_CHANNEL:

      case Config.SPOT_TRADES_CHANNEL:
        {
          CurrencyPair instrument = (CurrencyPair) ArrayUtils.get(args, 0);
          Objects.requireNonNull(instrument);
          payload = CurrencyPairPayload.builder().currencyPair(instrument).build();
          break;
        }
      case Config.FUTURES_USER_ORDERS_CHANNEL:
      case Config.FUTURES_TICKET_AND_FUNDING_CHANNEL:
      case Config.FUTURES_ORDERBOOK_TICKER_CHANNEL:
      case Config.SPOT_ORDERBOOK_TICKER_CHANNEL:
      case Config.FUTURES_TRADES_CHANNEL:
        {
          Instrument instrument = (Instrument) ArrayUtils.get(args, 0);
          Objects.requireNonNull(instrument);
          payload = InstrumentPayload.builder().instrument(instrument).build();
          break;
        }
      // channel requires currency pair, level, interval in payload
      case Config.SPOT_ORDERBOOK_CHANNEL:
        {
          CurrencyPair currencyPair = (CurrencyPair) ArrayUtils.get(args, 0);
          Integer orderBookLevel = (Integer) ArrayUtils.get(args, 1);
          Duration updateSpeed = (Duration) ArrayUtils.get(args, 2);
          Validate.noNullElements(new Object[] {currencyPair, orderBookLevel, updateSpeed});
          payload =
              CurrencyPairLevelIntervalPayload.builder()
                  .currencyPair(currencyPair)
                  .orderBookLevel(orderBookLevel)
                  .updateSpeed(updateSpeed)
                  .build();
          break;
        }
      case Config.SPOT_ORDERBOOKV2_CHANNEL:
        {
          CurrencyPair currencyPair = (CurrencyPair) ArrayUtils.get(args, 0);
          Integer orderBookLevel = (Integer) ArrayUtils.get(args, 1);
          Validate.noNullElements(new Object[] {currencyPair, orderBookLevel});
          Validate.isTrue(
              Config.SPOT_ORDERBOOKV2_LEVELS.contains(orderBookLevel),
              "Gate.io channel %s supports order book levels %s, but requested: %s",
              Config.SPOT_ORDERBOOKV2_CHANNEL,
              Config.SPOT_ORDERBOOKV2_LEVELS,
              orderBookLevel);
          payload =
              OrderBookV2RequestPayload.builder()
                  .instrument(currencyPair)
                  .orderBookLevel(orderBookLevel)
                  .build();
          break;
        }
      case Config.FUTURES_ORDERBOOKV2_CHANNEL:
        {
          Instrument instrument = (Instrument) ArrayUtils.get(args, 0);
          CurrencyPair currencyPair =
              new CurrencyPair(instrument.getBase(), instrument.getCounter());
          Integer orderBookLevel = (Integer) ArrayUtils.get(args, 1);
          Validate.noNullElements(new Object[] {instrument, orderBookLevel});
          payload =
              OrderBookV2RequestPayload.builder()
                  .instrument(currencyPair)
                  .orderBookLevel(orderBookLevel)
                  .build();
          break;
        }
      // futures positions: [user id placeholder, contract] or [user id placeholder, "!all"]
      case Config.FUTURES_POSITIONS_CHANNEL:
        {
          Instrument instrument = (Instrument) ArrayUtils.get(args, 0);
          payload = FuturesPositionsPayload.builder().instrument(instrument).build();
          break;
        }
      // channel requires currency pair or default value for all
      case Config.SPOT_USER_ORDERS_CHANNEL:
      case Config.SPOT_USER_TRADES_CHANNEL:
        {
          CurrencyPair currencyPair = (CurrencyPair) ArrayUtils.get(args, 0);
          if (currencyPair == null) {
            payload = StringPayload.builder().data("!all").build();
          } else {
            payload = CurrencyPairPayload.builder().currencyPair(currencyPair).build();
          }
          break;
        }

      default:
        payload = EmptyPayload.builder().build();
    }

    // add auth for private channels
    if (Config.PRIVATE_CHANNELS.contains(channelName)) {
      request.setAuthInfo(
          AuthInfo.builder()
              .method("api_key")
              .key(apiKey)
              .sign(
                  gateioStreamingAuthHelper.sign(
                      channelName,
                      event.getValue(),
                      String.valueOf(request.getTime().getEpochSecond())))
              .build());
    }
    request.setPayload(payload);

    return request;
  }

  @Override
  protected WebSocketClientExtensionHandler getWebSocketClientExtensionHandler() {
    return WebSocketClientCompressionAllowClientNoContextAndServerNoContextHandler.INSTANCE;
  }

  /**
   * Returns a JSON String containing the unsubscribe message.
   *
   * @param uniqueChannelName e.g. spot.order_book-BTC/USDT
   * @param args CurrencyPair to subscribe and additional channel-specific arguments
   * @return unsubscribe message
   */
  @Override
  public String getUnsubscribeMessage(String uniqueChannelName, Object... args) throws IOException {
    String generalChannelName = uniqueChannelName.split(Config.CHANNEL_NAME_DELIMITER)[0];
    GateioWsRequest unsubscribeMessage = getWsRequest(generalChannelName, Event.UNSUBSCRIBE, args);
    return objectMapper.writeValueAsString(unsubscribeMessage);
  }

  @Override
  public void messageHandler(String message) {
    log.debug("Received message: {}", message);

    // Parse incoming message
    try {

      // process only update messages
      JsonNode jsonNode = objectMapper.readTree(message);
      String event = jsonNode.path("event") != null ? jsonNode.path("event").asText() : "";
      if (!"update".equals(event)) {
        handleSubscriptionAck(jsonNode);
        return;
      }

      GateioWsNotification notification =
          objectMapper.treeToValue(jsonNode, GateioWsNotification.class);

      // process arrays in "result" field -> emit each item separately
      if (notification instanceof GateioMultipleUserTradeNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else if (notification
          instanceof GateioMultipleSpotBalanceNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else if (notification instanceof GateioMultipleOrderSpotNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else if (notification
          instanceof GateioMultipleOrderFuturesNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else if (notification
          instanceof GateioMultipleFuturesPositionNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else if (notification
          instanceof GateioMultipleTickerAndFundingNotification multipleNotification) {
        multipleNotification.toSingleNotifications().forEach(this::handleMessage);
      } else handleMessage(notification);
    } catch (IOException e) {
      log.error("Error parsing incoming message to JSON: {}", message);
    }
  }

  /**
   * Reports a rejected subscribe request to the subscription it belongs to, instead of dropping the
   * acknowledgement. Other acks (e.g. unsubscribe) are only logged: an error there must not kill a
   * live stream that may have just been resubscribed.
   *
   * @param ack the acknowledgement received from Gate.io
   */
  private void handleSubscriptionAck(JsonNode ack) {
    JsonNode error = ack.path("error");
    if (error.isMissingNode() || error.isNull()) {
      return;
    }
    if (!"subscribe".equals(ack.path("event").asText())) {
      log.warn(
          "Non-subscribe ack for {} rejected: {} (not reported)",
          ack.path("channel").asText(),
          error);
      return;
    }
    String uniqueChannelName = getUniqueChannelNameFromAck(ack);
    if (uniqueChannelName == null) {
      log.error("Subscription to {} rejected: {}", ack.path("channel").asText(), error);
      return;
    }
    log.error("Subscription to {} rejected: {}", uniqueChannelName, error);
    handleChannelError(uniqueChannelName, new IOException("Subscription rejected: " + error));
  }

  /**
   * Resolves the subscription key an acknowledgement belongs to, e.g. {@code spot.obu-SOL/USDT} for
   * the payload {@code ["ob.SOL_USDT.100"]}.
   *
   * @param ack the acknowledgement received from Gate.io
   * @return the subscription key, or null when the payload carries no instrument
   */
  private static String getUniqueChannelNameFromAck(JsonNode ack) {
    JsonNode channelNode = ack.path("channel");
    JsonNode payload = ack.path("payload");
    if (channelNode.isMissingNode() || !payload.isArray() || payload.isEmpty()) {
      return null;
    }
    if (Config.FUTURES_POSITIONS_CHANNEL.equals(channelNode.asText())) {
      // futures.positions payload is [user id placeholder, contract]: "!all" matches the bare
      // channel subscription, a contract matches its per-contract subscription key
      if (payload.size() < 2) {
        return null;
      }
      String contract = payload.get(1).asText();
      if ("!all".equals(contract)) {
        return channelNode.asText();
      }
      if (!contract.contains("_")) {
        return null;
      }
      return channelNode.asText()
          + Config.CHANNEL_NAME_DELIMITER
          + new FuturesContract(new CurrencyPair(contract.replace('_', '/')), "PERP");
    }
    String parameter = payload.get(0).asText();
    String instrumentName = parameter.startsWith("ob.") ? parameter.substring(3) : parameter;
    int levelSeparator = instrumentName.lastIndexOf('.');
    if (levelSeparator > 0) {
      instrumentName = instrumentName.substring(0, levelSeparator);
    }
    if (!instrumentName.contains("_")) {
      return null;
    }
    if (channelNode.asText().startsWith("futures.")) {
      // A futures acknowledgement carries only the currency pair, while the subscription key holds
      // the contract (e.g. futures.obu-BTC/USDT:PERP), so the key cannot be resolved here
      return null;
    }
    return channelNode.asText()
        + Config.CHANNEL_NAME_DELIMITER
        + new StringToCurrencyPairConverter().convert(instrumentName);
  }

  @Override
  protected void handleChannelMessage(String channel, GateioWsNotification message) {
    if (channel == null) {
      log.debug("Channel provided is null");
      return;
    }

    // user trade can be emitted to 2 channels
    if (message instanceof GateioSingleUserTradeNotification) {

      // subscription that listens to all currency pairs
      NettyStreamingService<GateioWsNotification>.Subscription broadcast =
          channels.get(USERTRADES_BROADCAST_CHANNEL_NAME);
      if (broadcast != null && broadcast.getEmitter() != null) {
        broadcast.getEmitter().onNext(message);
      }

      // subscription that listens to specific currency pair
      NettyStreamingService<GateioWsNotification>.Subscription specific = channels.get(channel);
      if (specific != null && specific.getEmitter() != null) {
        specific.getEmitter().onNext(message);
      }

    } else if (message instanceof GateioSingleFuturesPositionNotification) {
      // a position update can be emitted to the all-contracts subscription and to the
      // subscription of its own contract (whose key carries the contract suffix)
      NettyStreamingService<GateioWsNotification>.Subscription broadcast =
          channels.get(Config.FUTURES_POSITIONS_CHANNEL);
      if (broadcast != null && broadcast.getEmitter() != null) {
        broadcast.getEmitter().onNext(message);
      }

      NettyStreamingService<GateioWsNotification>.Subscription specific = channels.get(channel);
      if (specific != null && specific != broadcast && specific.getEmitter() != null) {
        specific.getEmitter().onNext(message);
      }

    } else {
      super.handleChannelMessage(channel, message);
    }
  }

  @Override
  protected DefaultHttpHeaders getCustomHeaders() {
    // https://www.gate.com/announcements/article/48788
    DefaultHttpHeaders customHeaders = super.getCustomHeaders();
    customHeaders.add("X-Gate-Size-Decimal", "1");
    return customHeaders;
  }

  public void pingPongDisconnectIfConnected() {
    if (pingPongSubscription != null && !pingPongSubscription.isDisposed()) {
      pingPongSubscription.dispose();
    }
  }
}
