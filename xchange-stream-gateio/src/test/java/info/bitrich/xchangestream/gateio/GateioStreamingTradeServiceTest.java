package info.bitrich.xchangestream.gateio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.knowm.xchange.dto.Order.OrderStatus.FILLED;
import static org.knowm.xchange.dto.Order.OrderStatus.OPEN;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioMultipleOrderFuturesNotification;
import info.bitrich.xchangestream.gateio.dto.response.order.GateioMultipleOrderSpotNotification;
import info.bitrich.xchangestream.gateio.dto.response.position.FuturesPositionPayload;
import info.bitrich.xchangestream.gateio.dto.response.position.GateioMultipleFuturesPositionNotification;
import info.bitrich.xchangestream.gateio.dto.response.position.GateioSingleFuturesPositionNotification;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.GateioMultipleUserTradeNotification;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.observers.TestObserver;
import io.reactivex.rxjava3.subjects.PublishSubject;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.UserTrade;
import org.knowm.xchange.gateio.GateioResilience;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.params.DefaultCancelOrderByInstrumentAndIdParams;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GateioStreamingTradeServiceTest {

  @Mock GateioStreamingService gateioStreamingService;
  @Mock GateioUserTradeStreamingService gateioUserTradeStreamingService;
  GateioStreamingTradeService gateioStreamingTradeService;
  Map<Instrument, InstrumentMetaData> instrumentsMetaData = new HashMap<>();
  ExchangeMetaData exchangeMetaData;
  ObjectMapper objectMapper = Config.getInstance().getObjectMapper();
  Instrument instrumentFuture = new FuturesContract(CurrencyPair.ETH_USDT, "PERP");
  Duration ws_timeout = Duration.ofSeconds(1);

  @BeforeEach
  void setup() {
    InstrumentMetaData instrumentMetaData =
        InstrumentMetaData.builder().contractValue(new BigDecimal("0.01")).build();
    instrumentsMetaData.put(instrumentFuture, instrumentMetaData);
    exchangeMetaData = new ExchangeMetaData(instrumentsMetaData, null, null, null, null);
    gateioStreamingTradeService =
        new GateioStreamingTradeService(
            gateioStreamingService,
            exchangeMetaData,
            gateioUserTradeStreamingService,
            GateioResilience.createRegistries(true),
            ws_timeout);
  }

  @Test
  void user_trades_btc() throws Exception {
    GateioWsNotification multipleNotification = readNotification("spot.usertrades.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleUserTradeNotification.class);
    GateioWsNotification notification =
        ((GateioMultipleUserTradeNotification) multipleNotification).toSingleNotifications().get(0);

    when(gateioStreamingService.subscribeChannel(eq("spot.usertrades"), eq(CurrencyPair.BTC_USDT)))
        .thenReturn(Observable.just(notification));

    Observable<UserTrade> observable =
        gateioStreamingTradeService.getUserTrades(CurrencyPair.BTC_USDT);

    TestObserver<UserTrade> testObserver = observable.test();

    UserTrade actual = testObserver.awaitCount(1).values().get(0);

    testObserver.dispose();

    UserTrade expected =
        UserTrade.builder()
            .instrument(CurrencyPair.BTC_USDT)
            .id("6068323582")
            .orderId("381004078014")
            .orderUserReference("3")
            .originalAmount(new BigDecimal("0.00003"))
            .feeAmount(new BigDecimal("0.00000006"))
            .feeCurrency(Currency.BTC)
            .price(new BigDecimal("29441.1"))
            .timestamp(Date.from(Instant.ofEpochMilli(1605176741123L)))
            .type(OrderType.BID)
            .build();

    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void order_changes_btc() throws Exception {
    GateioWsNotification multipleNotification = readNotification("spot.orders.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleOrderSpotNotification.class);
    GateioWsNotification notification =
        ((GateioMultipleOrderSpotNotification) multipleNotification).toSingleNotifications().get(0);
    when(gateioStreamingService.subscribeChannel(eq("spot.orders"), eq(CurrencyPair.BTC_USDT)))
        .thenReturn(Observable.just(notification));

    Observable<Order> observable =
        gateioStreamingTradeService.getOrderChanges(CurrencyPair.BTC_USDT);

    TestObserver<Order> testObserver = observable.test();

    testObserver.awaitCount(1).assertNoErrors().assertValueCount(1);
    Order actual = testObserver.values().get(0);

    testObserver.dispose();

    assertThat(actual.getId()).isEqualTo("399123456");
    assertThat(actual.getInstrument()).isEqualTo(CurrencyPair.BTC_USDT);
    assertThat(actual.getType()).isEqualTo(OrderType.ASK);
    assertThat(actual.getOriginalAmount()).isEqualByComparingTo("0.0001");
    assertThat(actual.getStatus()).isEqualTo(OPEN);
    assertThat(actual.getUserReference()).isEqualTo("t-testtext");
    assertThat(actual.getTimestamp().getTime()).isEqualTo(1694655225315L);
    assertThat(actual.getFeeCurrency()).isEqualTo(Currency.USDT);
    assertThat(actual instanceof LimitOrder).isTrue();
    assertThat(((LimitOrder) actual).getLimitPrice()).isEqualTo(new BigDecimal("26253.3"));
  }

  @Test
  void order_changes_future_market() throws Exception {
    GateioWsNotification multipleNotification =
        readNotification("futures.market.orders.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleOrderFuturesNotification.class);
    GateioWsNotification notification =
        ((GateioMultipleOrderFuturesNotification) multipleNotification)
            .toSingleNotifications()
            .get(0);

    Instrument futuresContract = new FuturesContract(CurrencyPair.ETH_USDT, "PERP");

    when(gateioStreamingService.subscribeChannel(eq("futures.orders"), eq(futuresContract)))
        .thenReturn(Observable.just(notification));

    Observable<Order> observable = gateioStreamingTradeService.getOrderChanges(futuresContract);

    TestObserver<Order> testObserver = observable.test();

    Order actual = testObserver.awaitCount(1).values().get(0);

    testObserver.dispose();

    assertThat(actual.getId()).isEqualTo("63894852561217706");
    assertThat(actual.getType()).isEqualTo(OrderType.BID);
    assertThat(actual.getOriginalAmount()).isEqualByComparingTo("0.001");
    assertThat(actual.getTimestamp().getTime()).isEqualTo(1781206401495L);
    assertThat(actual.getInstrument()).isEqualTo(futuresContract);
    assertThat(actual.getRemainingAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(actual.getAveragePrice()).isEqualTo(new BigDecimal("1688.72"));
    assertThat(actual instanceof MarketOrder).isEqualTo(true);
    assertThat(actual.getFee()).isEqualTo(new BigDecimal("0.00084436"));
    // Gate.io does not report the fee currency for futures orders, it is the settlement currency
    assertThat(actual.getFeeCurrency()).isEqualTo(Currency.USDT);
  }

  @Test
  void order_changes_future_limit_new() throws Exception {
    GateioWsNotification multipleNotification =
        readNotification("futures.limit.new.orders.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleOrderFuturesNotification.class);
    GateioWsNotification notification =
        ((GateioMultipleOrderFuturesNotification) multipleNotification)
            .toSingleNotifications()
            .get(0);

    Instrument futuresContract = new FuturesContract(CurrencyPair.ETH_USDT, "PERP");

    when(gateioStreamingService.subscribeChannel(eq("futures.orders"), eq(futuresContract)))
        .thenReturn(Observable.just(notification));

    Observable<Order> observable = gateioStreamingTradeService.getOrderChanges(futuresContract);

    TestObserver<Order> testObserver = observable.test();

    Order actual = testObserver.awaitCount(1).values().get(0);

    testObserver.dispose();

    assertThat(actual.getId()).isEqualTo("63894852562023389");
    assertThat(actual.getType()).isEqualTo(OrderType.BID);
    assertThat(actual.getOriginalAmount()).isEqualByComparingTo("0.001");
    assertThat(actual.getTimestamp().getTime()).isEqualTo(1781207041467L);
    assertThat(actual.getInstrument()).isEqualTo(futuresContract);
    assertThat(actual.getRemainingAmount()).isEqualByComparingTo(new BigDecimal("0.001"));
    assertThat(actual.getAveragePrice()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(actual instanceof LimitOrder).isEqualTo(true);
    assert actual instanceof LimitOrder;
    assertThat(((LimitOrder) actual).getLimitPrice()).isEqualTo(new BigDecimal("1686"));
    assertThat(actual.getFee()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(actual.getFeeCurrency()).isEqualTo(Currency.USDT);
    assertThat(actual.getStatus().compareTo(OPEN));
  }

  @Test
  void order_changes_future_limit_filled() throws Exception {
    GateioWsNotification multipleNotification =
        readNotification("futures.limit.filled.orders.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleOrderFuturesNotification.class);
    GateioWsNotification notification =
        ((GateioMultipleOrderFuturesNotification) multipleNotification)
            .toSingleNotifications()
            .get(0);

    Instrument futuresContract = new FuturesContract(CurrencyPair.ETH_USDT, "PERP");

    when(gateioStreamingService.subscribeChannel(eq("futures.orders"), eq(futuresContract)))
        .thenReturn(Observable.just(notification));

    Observable<Order> observable = gateioStreamingTradeService.getOrderChanges(futuresContract);

    TestObserver<Order> testObserver = observable.test();

    Order actual = testObserver.awaitCount(1).values().get(0);

    testObserver.dispose();

    assertThat(actual.getId()).isEqualTo("63894852562023389");
    assertThat(actual.getType()).isEqualTo(OrderType.BID);
    assertThat(actual.getOriginalAmount()).isEqualByComparingTo("0.001");
    assertThat(actual.getTimestamp().getTime()).isEqualTo(1781207048448L);
    assertThat(actual.getInstrument()).isEqualTo(futuresContract);
    assertThat(actual.getRemainingAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(actual.getAveragePrice()).isEqualTo(new BigDecimal("1686"));
    assertThat(actual instanceof LimitOrder).isEqualTo(true);
    assertThat(actual.getFee()).isEqualTo(new BigDecimal("0.0003372"));
    assertThat(actual.getFeeCurrency()).isEqualTo(Currency.USDT);
    assertThat(actual.getStatus().compareTo(FILLED));
  }

  @Test
  void position_changes_hedge_both_sides() throws Exception {
    GateioWsNotification multipleNotification = readNotification("futures.positions.update.json");
    assertThat(multipleNotification).isInstanceOf(GateioMultipleFuturesPositionNotification.class);
    var singles =
        ((GateioMultipleFuturesPositionNotification) multipleNotification).toSingleNotifications();

    when(gateioStreamingService.subscribeChannel(eq("futures.positions"), eq(instrumentFuture)))
        .thenReturn(Observable.fromIterable(singles));

    TestObserver<OpenPosition> testObserver =
        gateioStreamingTradeService.getPositionChanges(instrumentFuture).test();

    testObserver.awaitCount(2).assertNoErrors().assertValueCount(2);
    OpenPosition longPosition = testObserver.values().get(0);
    assertThat(longPosition.getInstrument()).isEqualTo(instrumentFuture);
    assertThat(longPosition.getType()).isEqualTo(OpenPosition.Type.LONG);
    assertThat(longPosition.getSize()).isEqualByComparingTo(new BigDecimal("1.5"));
    assertThat(longPosition.getPrice()).isEqualByComparingTo(new BigDecimal("1800.5"));
    assertThat(longPosition.getLiquidationPrice()).isEqualByComparingTo(new BigDecimal("900.25"));
    assertThat(longPosition.getMarginMode()).isEqualTo(OpenPosition.MarginMode.CROSS);
    assertThat(longPosition.getUnRealisedPnl()).isNull();
    assertThat(longPosition.getUpdatedAt()).isEqualTo(Instant.ofEpochMilli(1628736848321L));

    OpenPosition shortPosition = testObserver.values().get(1);
    assertThat(shortPosition.getType()).isEqualTo(OpenPosition.Type.SHORT);
    assertThat(shortPosition.getSize()).isEqualByComparingTo(BigDecimal.valueOf(2));
    assertThat(shortPosition.getMarginMode()).isEqualTo(OpenPosition.MarginMode.ISOLATED);

    testObserver.dispose();
  }

  @Test
  void position_changes_null_returns_all_positions() throws Exception {
    GateioWsNotification multipleNotification = readNotification("futures.positions.update.json");
    var singles =
        ((GateioMultipleFuturesPositionNotification) multipleNotification).toSingleNotifications();

    when(gateioStreamingService.subscribeChannel(eq("futures.positions"), any()))
        .thenReturn(Observable.fromIterable(singles));

    TestObserver<OpenPosition> testObserver =
        gateioStreamingTradeService.getPositionChanges((Instrument) null).test();

    testObserver.awaitCount(2).assertNoErrors().assertValueCount(2);
    testObserver.dispose();
  }

  @Test
  void position_changes_rejects_non_futures_instrument() {
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> gateioStreamingTradeService.getPositionChanges(CurrencyPair.BTC_USDT))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("FuturesContract");
  }

  @Test
  void position_changes_zero_size_dual_long_is_long() {
    var payload =
        FuturesPositionPayload.builder()
            .contract(instrumentFuture)
            .size(BigDecimal.ZERO)
            .mode("dual_long")
            .entryPrice(new BigDecimal("1800"))
            .build();
    var notification =
        GateioSingleFuturesPositionNotification.builder()
            .result(payload)
            .channel("futures.positions")
            .build();

    when(gateioStreamingService.subscribeChannel(eq("futures.positions"), eq(instrumentFuture)))
        .thenReturn(Observable.just(notification));

    TestObserver<OpenPosition> testObserver =
        gateioStreamingTradeService.getPositionChanges(instrumentFuture).test();

    testObserver.awaitCount(1).assertNoErrors().assertValueCount(1);
    assertThat(testObserver.values().get(0).getType()).isEqualTo(OpenPosition.Type.LONG);
    assertThat(testObserver.values().get(0).getSize()).isEqualByComparingTo(BigDecimal.ZERO);
    testObserver.dispose();
  }

  @Test
  void place_limit_order_future_first_message_error() throws Exception {
    String errorJson =
        "{\"header\":{\"response_time\":\"1791112811535\",\"status\":\"400\","
            + "\"event\":\"api\",\"client_id\":\"0xc2487f6708\",\"conn_id\":\"a2b43cee21da6bac\""
            + ",\"conn_trace_id\":\"197b19d544a92b8fe0ff5474de9ed973\",\"trace_id\":\"e1d9972b115b00848ea79e174558772a\""
            + ",\"x_in_time\":1791112811535779,\"x_out_time\":1791112811535823},\"data\":{\"errs\":{\"label\":\"PARAM_ERROR\""
            + ",\"message\":\"req channel not support\"}},\"request_id\":\"1791112811\"}";
    JsonNode errorNode = objectMapper.readTree(errorJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(errorNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "1",
            new Date(),
            new BigDecimal("100"));
    Single<String> single = gateioStreamingTradeService.placeLimitOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("PARAM_ERROR");
  }

  @Test
  void place_limit_order_future_two_messages_both_success() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    String orderResultJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);
    JsonNode resultNode = objectMapper.readTree(orderResultJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "1",
            new Date(),
            new BigDecimal("100"));
    Single<String> single = gateioStreamingTradeService.placeLimitOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);
    subject.onNext(resultNode);

    testObserver.awaitDone(ws_timeout.toMillis() + 500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("0");
  }

  @Test
  void place_limit_order_future_second_message_error() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    String errorJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "400",
            "channel": "futures.order_place"
          },
          "data": {
            "errs": {
              "label": "INVALID_PARAM_VALUE",
              "message": "order size too small"
            }
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);
    JsonNode errorNode = objectMapper.readTree(errorJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "1",
            new Date(),
            new BigDecimal("100"));
    Single<String> single = gateioStreamingTradeService.placeLimitOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);
    subject.onNext(errorNode);

    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("INVALID_PARAM_VALUE");
  }

  @Test
  void place_limit_order_future_single_success_message_timeout() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "1",
            new Date(),
            new BigDecimal("100"));
    Single<String> single = gateioStreamingTradeService.placeLimitOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);

    testObserver.awaitDone(ws_timeout.toMillis() + 500, TimeUnit.MILLISECONDS);
    testObserver.assertError(TimeoutException.class);
  }

  @Test
  void place_limit_order_future_single_success_message_error() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(ackNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "1",
            new Date(),
            new BigDecimal("100"));
    Single<String> single = gateioStreamingTradeService.placeLimitOrder(order);

    TestObserver<String> testObserver = single.test();

    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("-1");
  }

  @Test
  void place_market_order_future_first_message_error() throws Exception {
    String errorJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "400",
            "channel": "futures.order_place"
          },
          "data": {
            "errs": {
              "label": "INSUFFICIENT_AVAILABLE",
              "message": "insufficient balance"
            }
          }
        }
        """;
    JsonNode errorNode = objectMapper.readTree(errorJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(errorNode));

    MarketOrder order =
        new MarketOrder(OrderType.BID, new BigDecimal("1"), instrumentFuture, "1", new Date());
    Single<String> single = gateioStreamingTradeService.placeMarketOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("INSUFFICIENT_AVAILABLE");
  }

  @Test
  void place_market_order_future_two_messages_both_success() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    String orderResultJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);
    JsonNode resultNode = objectMapper.readTree(orderResultJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    MarketOrder order =
        new MarketOrder(OrderType.BID, new BigDecimal("1"), instrumentFuture, "1", new Date());
    Single<String> single = gateioStreamingTradeService.placeMarketOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);
    subject.onNext(resultNode);

    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("0");
  }

  @Test
  void place_market_order_future_second_message_error() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    String errorJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "400",
            "channel": "futures.order_place"
          },
          "data": {
            "errs": {
              "label": "INVALID_PARAM_VALUE",
              "message": "order size too small"
            }
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);
    JsonNode errorNode = objectMapper.readTree(errorJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    MarketOrder order =
        new MarketOrder(OrderType.BID, new BigDecimal("1"), instrumentFuture, "1", new Date());
    Single<String> single = gateioStreamingTradeService.placeMarketOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);
    subject.onNext(errorNode);

    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("INVALID_PARAM_VALUE");
  }

  @Test
  void place_market_order_future_single_success_message_timeout() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);

    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(subject);

    MarketOrder order =
        new MarketOrder(OrderType.BID, new BigDecimal("1"), instrumentFuture, "1", new Date());
    Single<String> single = gateioStreamingTradeService.placeMarketOrder(order);

    TestObserver<String> testObserver = single.test();
    subject.onNext(ackNode);

    testObserver.awaitDone(ws_timeout.toMillis() + 500, TimeUnit.MILLISECONDS);
    testObserver.assertError(TimeoutException.class);
  }

  @Test
  void place_market_order_future_single_success_message_error() throws Exception {
    String ackJson =
        """
        {
          "request_id": "123",
          "header": {
            "status": "200",
            "channel": "futures.order_place"
          },
          "data": {
            "result": {}
          }
        }
        """;
    JsonNode ackNode = objectMapper.readTree(ackJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_PLACE_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(ackNode));

    MarketOrder order =
        new MarketOrder(OrderType.BID, new BigDecimal("1"), instrumentFuture, "1", new Date());
    Single<String> single = gateioStreamingTradeService.placeMarketOrder(order);

    TestObserver<String> testObserver = single.test();

    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("-1");
  }

  @Test
  void spot_cancels_are_limited_separately_from_futures_cancels() {
    assertThat(GateioStreamingTradeService.cancelRateLimiterName(CurrencyPair.BTC_USDT))
        .isEqualTo(GateioResilience.WS_CANCEL_ORDER);
    assertThat(GateioStreamingTradeService.cancelRateLimiterName(instrumentFuture))
        .isEqualTo(GateioResilience.WS_FUTURES_CANCEL_ORDER);
  }

  @Test
  void changeOrder_spot_returns_zero_on_success() throws Exception {
    String amendJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "200",
            "channel": "spot.order_amend"
          },
          "data": {
            "result": {
              "id": "1852454420",
              "currency_pair": "BTC_USDT",
              "price": "65000",
              "amount": "0.001",
              "status": "open"
            }
          }
        }
        """;
    JsonNode amendNode = objectMapper.readTree(amendJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(amendNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));
    Single<String> single = gateioStreamingTradeService.changeOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("0");
  }

  @Test
  void changeOrder_spot_times_out_without_response() throws Exception {
    PublishSubject<JsonNode> subject = PublishSubject.create();
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(subject);

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));
    Single<String> single = gateioStreamingTradeService.changeOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(ws_timeout.toMillis() + 500, TimeUnit.MILLISECONDS);
    testObserver.assertError(TimeoutException.class);
  }

  @Test
  void changeOrder_spot_maps_error_label() throws Exception {
    String errorJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "400",
            "channel": "spot.order_amend"
          },
          "data": {
            "errs": {
              "label": "INSUFFICIENT_AVAILABLE",
              "message": "Insufficient balance"
            }
          }
        }
        """;
    JsonNode errorNode = objectMapper.readTree(errorJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(errorNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));
    Single<String> single = gateioStreamingTradeService.changeOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("INSUFFICIENT_AVAILABLE");
  }

  @Test
  void changeOrder_spot_maps_unknown_error_label() throws Exception {
    String errorJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "400",
            "channel": "spot.order_amend"
          },
          "data": {
            "errs": {
              "label": "ORDER_NOT_FOUND",
              "message": "Not order found by id"
            }
          }
        }
        """;
    JsonNode errorNode = objectMapper.readTree(errorJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(errorNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));
    Single<String> single = gateioStreamingTradeService.changeOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("ORDER_NOT_FOUND");
  }

  @Test
  void changeOrder_spot_consumes_the_ws_place_order_quota() throws Exception {
    ResilienceRegistries spotRegistries = GateioResilience.createRegistries(false);
    GateioStreamingTradeService spotTradeService =
        new GateioStreamingTradeService(
            gateioStreamingService,
            exchangeMetaData,
            gateioUserTradeStreamingService,
            spotRegistries,
            ws_timeout);
    RateLimiter wsPlaceOrder =
        spotRegistries.rateLimiters().rateLimiter(GateioResilience.WS_PLACE_ORDER);
    assertThat(wsPlaceOrder.getMetrics().getAvailablePermissions()).isEqualTo(10);

    String amendJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "200",
            "channel": "spot.order_amend"
          },
          "data": {
            "result": {
              "id": "1852454420",
              "currency_pair": "BTC_USDT"
            }
          }
        }
        """;
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(objectMapper.readTree(amendJson)));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));
    spotTradeService.changeOrder(order).test().awaitDone(500, TimeUnit.MILLISECONDS);

    assertThat(wsPlaceOrder.getMetrics().getAvailablePermissions()).isEqualTo(9);
  }

  @Test
  void changeOrder_futures_returns_zero_on_success() throws Exception {
    String amendJson =
        """
        {
          "request_id": "req-5",
          "header": {
            "status": "200",
            "channel": "futures.order_amend"
          },
          "data": {
            "result": {
              "id": 123456,
              "contract": "ETH_USDT",
              "size": 1
            }
          }
        }
        """;
    JsonNode amendNode = objectMapper.readTree(amendJson);

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_AMEND_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(amendNode));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "123456",
            new Date(),
            new BigDecimal("1686"));
    Single<String> single = gateioStreamingTradeService.changeOrder(order);

    TestObserver<String> testObserver = single.test();
    testObserver.awaitDone(500, TimeUnit.MILLISECONDS);
    testObserver.assertComplete();
    testObserver.assertValue("0");
  }

  @Test
  void changeOrder_spot_returns_minus_one_when_response_has_no_errs() throws Exception {
    String noErrsJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "400",
            "channel": "spot.order_amend"
          },
          "data": {}
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(objectMapper.readTree(noErrsJson)));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));

    gateioStreamingTradeService
        .changeOrder(order)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("-1");
  }

  @Test
  void changeOrder_spot_returns_minus_one_when_response_has_no_header() throws Exception {
    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(objectMapper.readTree("{}")));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));

    gateioStreamingTradeService
        .changeOrder(order)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("-1");
  }

  @Test
  void changeOrder_futures_returns_minus_one_when_response_has_no_errs() throws Exception {
    String noErrsJson =
        """
        {
          "request_id": "req-5",
          "header": {
            "status": "400",
            "channel": "futures.order_amend"
          },
          "data": {}
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.FUTURES_ORDER_AMEND_CHANNEL), anyString(), any(), any()))
        .thenReturn(Observable.just(objectMapper.readTree(noErrsJson)));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("1"),
            instrumentFuture,
            "123456",
            new Date(),
            new BigDecimal("1686"));

    gateioStreamingTradeService
        .changeOrder(order)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("-1");
  }

  @Test
  void changeOrder_spot_returns_message_when_label_is_missing() throws Exception {
    String errorJson =
        """
        {
          "request_id": "req-4",
          "header": {
            "status": "400",
            "channel": "spot.order_amend"
          },
          "data": {
            "errs": {
              "message": "Order not found"
            }
          }
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_AMEND_CHANNEL), anyString(), any(LimitOrder.class)))
        .thenReturn(Observable.just(objectMapper.readTree(errorJson)));

    LimitOrder order =
        new LimitOrder(
            OrderType.BID,
            new BigDecimal("0.001"),
            CurrencyPair.BTC_USDT,
            "1852454420",
            new Date(),
            new BigDecimal("65000"));

    gateioStreamingTradeService
        .changeOrder(order)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("Order not found");
  }

  @Test
  void cancelOrder_spot_returns_zero_on_success() throws Exception {
    String cancelJson =
        """
        {
          "request_id": "req-6",
          "header": {
            "status": "200",
            "channel": "spot.order_cancel"
          },
          "data": {
            "result": {
              "id": "1852454420",
              "currency_pair": "BTC_USDT",
              "status": "cancelled"
            }
          }
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_CANCEL_CHANNEL), anyString(), any(), anyString()))
        .thenReturn(Observable.just(objectMapper.readTree(cancelJson)));

    DefaultCancelOrderByInstrumentAndIdParams params =
        new DefaultCancelOrderByInstrumentAndIdParams(CurrencyPair.BTC_USDT, "1852454420");

    gateioStreamingTradeService
        .cancelOrder(params)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("0");
  }

  @Test
  void cancelOrder_spot_returns_error_code_or_message() throws Exception {
    String errorJson =
        """
        {
          "request_id": "req-6",
          "header": {
            "status": "400",
            "channel": "spot.order_cancel"
          },
          "data": {
            "errs": {
              "label": "ORDER_NOT_FOUND",
              "message": "Order not found"
            }
          }
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_CANCEL_CHANNEL), anyString(), any(), anyString()))
        .thenReturn(Observable.just(objectMapper.readTree(errorJson)));

    DefaultCancelOrderByInstrumentAndIdParams params =
        new DefaultCancelOrderByInstrumentAndIdParams(CurrencyPair.BTC_USDT, "1852454420");

    gateioStreamingTradeService
        .cancelOrder(params)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("ORDER_NOT_FOUND");
  }

  @Test
  void cancelOrder_spot_returns_minus_one_when_response_has_no_errs() throws Exception {
    String errorJson =
        """
        {
          "request_id": "req-6",
          "header": {
            "status": "400",
            "channel": "spot.order_cancel"
          },
          "data": {}
        }
        """;

    when(gateioUserTradeStreamingService.subscribeChannel(
            eq(Config.SPOT_ORDER_CANCEL_CHANNEL), anyString(), any(), anyString()))
        .thenReturn(Observable.just(objectMapper.readTree(errorJson)));

    DefaultCancelOrderByInstrumentAndIdParams params =
        new DefaultCancelOrderByInstrumentAndIdParams(CurrencyPair.BTC_USDT, "1852454420");

    gateioStreamingTradeService
        .cancelOrder(params)
        .test()
        .awaitDone(500, TimeUnit.MILLISECONDS)
        .assertComplete()
        .assertValue("-1");
  }

  private GateioWsNotification readNotification(String resourceName) throws IOException {
    return objectMapper.readValue(
        getClass().getClassLoader().getResourceAsStream(resourceName), GateioWsNotification.class);
  }
}
