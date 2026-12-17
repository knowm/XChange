package info.bitrich.xchangestream.binance;

import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.ACCOUNT_UPDATE;
import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.EXECUTION_REPORT;
import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.ORDER_TRADE_UPDATE;
import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.TRADE_LITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.observers.TestObserver;
import io.reactivex.rxjava3.subjects.PublishSubject;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.BinanceExchange;
import org.knowm.xchange.binance.service.BinanceTradeService.BinanceOrderFlags;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.UserTrade;

class BinanceStreamingTradeServiceTest {

  private final ObjectMapper mapper = new ObjectMapper();
  private final BinanceExchange binanceExchange = mock(BinanceExchange.class);
  private final BinanceStreamingExchange exchange = mock(BinanceStreamingExchange.class);
  private final BinanceUserDataSpotStreamingService spotStreamingService =
      mock(BinanceUserDataSpotStreamingService.class);
  private final PublishSubject<JsonNode> executionReportSubject = PublishSubject.create();

  private BinanceStreamingTradeService streamingTradeService;

  @BeforeEach
  void setUp() {
    org.knowm.xchange.binance.BinanceAdapters.putSymbolMapping(
        "ASTRUSDT", new CurrencyPair("ASTR/USDT"));
    when(binanceExchange.isFuturesEnabled()).thenReturn(false);
    when(binanceExchange.isSpotEnabled()).thenReturn(true);
    when(spotStreamingService.isSocketOpen()).thenReturn(true);
    when(spotStreamingService.subscribeChannel(EXECUTION_REPORT))
        .thenReturn(executionReportSubject);

    streamingTradeService =
        new BinanceStreamingTradeService(
            binanceExchange, null, spotStreamingService, null, new ResilienceRegistries());
    streamingTradeService.openSubscriptions();

    when(exchange.getStreamingTradeService()).thenReturn(streamingTradeService);
  }

  @Test
  void testGetOrderChangesPartiallyFilled() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");
    TestObserver<Order> testObserver =
        exchange.getStreamingTradeService().getOrderChanges(currencyPair).test();

    JsonNode node;
    try (InputStream stream =
        getClass().getResourceAsStream("executionReportPartiallyFilled.json")) {
      node = mapper.readTree(stream);
    }
    executionReportSubject.onNext(node.get("event"));

    testObserver.assertValueCount(1);
    testObserver.assertNoErrors();

    Order order = testObserver.values().get(0);
    assertThat(order).isInstanceOf(MarketOrder.class);
    assertThat(order.getType()).isEqualTo(Order.OrderType.BID);
    assertThat(order.getInstrument()).isEqualTo(currencyPair);
    assertThat(order.getId()).isEqualTo("969447355");
    assertThat(order.getUserReference()).isEqualTo("nNpwwu8V2B5UwBlKIVrQ");
    assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.PARTIALLY_FILLED);
    assertThat(order.getOriginalAmount()).isEqualByComparingTo(new BigDecimal("11000.00000000"));
    assertThat(order.getCumulativeAmount()).isEqualByComparingTo(new BigDecimal("10000.00000000"));
    assertThat(order.getAveragePrice()).isEqualByComparingTo(new BigDecimal("0.005614"));
    assertThat(order.getTimestamp()).isEqualTo(new Date(1793652977111L));
    assertThat(order.hasFlag(BinanceOrderFlags.withClientId("nNpwwu8V2B5UwBlKIVrQ"))).isTrue();
    assertThat(order.getFee()).isNull();
    assertThat(order.getFeeCurrency()).isEqualTo(Currency.getInstance("BNB"));
  }

  @Test
  void testGetOrderChangesFilled() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");
    TestObserver<Order> testObserver =
        exchange.getStreamingTradeService().getOrderChanges(currencyPair).test();

    JsonNode node;
    try (InputStream stream = getClass().getResourceAsStream("executionReportFilled.json")) {
      node = mapper.readTree(stream);
    }
    executionReportSubject.onNext(node.get("event"));

    testObserver.assertValueCount(1);
    testObserver.assertNoErrors();

    Order order = testObserver.values().get(0);
    assertThat(order).isInstanceOf(MarketOrder.class);
    assertThat(order.getType()).isEqualTo(Order.OrderType.BID);
    assertThat(order.getInstrument()).isEqualTo(currencyPair);
    assertThat(order.getId()).isEqualTo("969447355");
    assertThat(order.getUserReference()).isEqualTo("nNpwwu8V2B5UwBlKIVrQ");
    assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.FILLED);
    assertThat(order.getOriginalAmount()).isEqualByComparingTo(new BigDecimal("11000.00000000"));
    assertThat(order.getCumulativeAmount()).isEqualByComparingTo(new BigDecimal("11000.00000000"));
    assertThat(order.getAveragePrice()).isEqualByComparingTo(new BigDecimal("0.005614364"));
    assertThat(order.getTimestamp()).isEqualTo(new Date(1793652977111L));
    assertThat(order.hasFlag(BinanceOrderFlags.withClientId("nNpwwu8V2B5UwBlKIVrQ"))).isTrue();
    assertThat(order.getFee()).isNull();
    assertThat(order.getFeeCurrency()).isEqualTo(Currency.getInstance("BNB"));
  }

  @Test
  void testGetOrderChangesFiltersOtherPairs() throws Exception {
    CurrencyPair ethPair = new CurrencyPair("ETH/USDT");

    TestObserver<Order> testObserver =
        exchange.getStreamingTradeService().getOrderChanges(ethPair).test();

    JsonNode node;
    try (InputStream stream =
        getClass().getResourceAsStream("executionReportPartiallyFilled.json")) {
      node = mapper.readTree(stream);
    }
    executionReportSubject.onNext(node.get("event"));

    testObserver.assertNoValues();
    testObserver.assertNoErrors();
  }

  @Test
  void testGetFuturesOrderChangesFilled() throws Exception {
    org.knowm.xchange.binance.BinanceAdapters.putSymbolMapping(
        "BTCUSDT", new CurrencyPair("BTC/USDT"));
    BinanceUserDataFutureStreamingService futureStreamingService =
        mock(BinanceUserDataFutureStreamingService.class);
    PublishSubject<JsonNode> orderTradeUpdateSubject = PublishSubject.create();
    when(futureStreamingService.isSocketOpen()).thenReturn(true);
    when(futureStreamingService.subscribeChannel(any())).thenReturn(PublishSubject.create());
    when(futureStreamingService.subscribeChannel(ORDER_TRADE_UPDATE))
        .thenReturn(orderTradeUpdateSubject);
    when(binanceExchange.isFuturesEnabled()).thenReturn(true);

    BinanceStreamingTradeService futuresTradeService =
        new BinanceStreamingTradeService(
            binanceExchange, futureStreamingService, null, null, new ResilienceRegistries());
    futuresTradeService.openSubscriptions();

    FuturesContract contract = new FuturesContract("BTC/USDT/PERP");
    TestObserver<Order> testObserver = futuresTradeService.getOrderChanges(contract).test();

    String json =
        "{\n"
            + "  \"e\": \"ORDER_TRADE_UPDATE\",\n"
            + "  \"E\": 1568879465651,\n"
            + "  \"T\": 1568879465650,\n"
            + "  \"o\": {\n"
            + "    \"s\": \"BTCUSDT\",\n"
            + "    \"c\": \"TEST_CLIENT_ID\",\n"
            + "    \"S\": \"BUY\",\n"
            + "    \"o\": \"LIMIT\",\n"
            + "    \"f\": \"GTC\",\n"
            + "    \"q\": \"1.000\",\n"
            + "    \"p\": \"10000.00\",\n"
            + "    \"ap\": \"10000.00\",\n"
            + "    \"sp\": \"0.00\",\n"
            + "    \"x\": \"TRADE\",\n"
            + "    \"X\": \"FILLED\",\n"
            + "    \"i\": 12345678,\n"
            + "    \"l\": \"1.000\",\n"
            + "    \"z\": \"1.000\",\n"
            + "    \"L\": \"10000.00\",\n"
            + "    \"N\": \"USDT\",\n"
            + "    \"n\": \"2.500000\",\n"
            + "    \"T\": 1568879465650,\n"
            + "    \"t\": \"88888\",\n"
            + "    \"b\": \"0\",\n"
            + "    \"a\": \"0\",\n"
            + "    \"m\": false,\n"
            + "    \"R\": false,\n"
            + "    \"wt\": \"CONTRACT_PRICE\",\n"
            + "    \"ot\": \"LIMIT\",\n"
            + "    \"ps\": \"BOTH\",\n"
            + "    \"cp\": false,\n"
            + "    \"AP\": \"0\",\n"
            + "    \"cr\": \"0\",\n"
            + "    \"pP\": false,\n"
            + "    \"rp\": \"0\",\n"
            + "    \"V\": \"NONE\",\n"
            + "    \"pm\": \"NONE\",\n"
            + "    \"gtd\": 0\n"
            + "  }\n"
            + "}";

    orderTradeUpdateSubject.onNext(mapper.readTree(json));

    testObserver.assertValueCount(1);
    testObserver.assertNoErrors();

    Order order = testObserver.values().get(0);
    assertThat(order.getId()).isEqualTo("12345678");
    assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.FILLED);
    assertThat(order.getFee()).isNull();
    assertThat(order.getFeeCurrency()).isEqualTo(Currency.getInstance("USDT"));
  }

  @Test
  void testGetUserTradesContinuesAfterUnmappedSymbol() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");
    TestObserver<UserTrade> testObserver = streamingTradeService.getUserTrades(currencyPair).test();

    executionReportSubject.onNext(executionReportFilled("UNKNOWNUSDT"));
    executionReportSubject.onNext(executionReportFilled("ASTRUSDT"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
    assertThat(testObserver.values().get(0).getInstrument()).isEqualTo(currencyPair);
  }

  @Test
  void testGetUserTradesWithUnmappedSymbol() throws Exception {
    CurrencyPair unmappedPair = new CurrencyPair("ZZZ/USDT");
    TestObserver<UserTrade> testObserver = streamingTradeService.getUserTrades(unmappedPair).test();

    executionReportSubject.onNext(executionReportFilled("ZZZUSDT"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
    UserTrade trade = testObserver.values().get(0);
    assertThat(trade.getInstrument()).isEqualTo(unmappedPair);
    assertThat(trade.getType()).isEqualTo(Order.OrderType.BID);
    assertThat(trade.getOriginalAmount()).isEqualByComparingTo("1000");
    assertThat(trade.getPrice()).isEqualByComparingTo("0.005618");
    assertThat(trade.getId()).isEqualTo("43249119");
    assertThat(trade.getOrderId()).isEqualTo("969447355");
  }

  @Test
  void testGetUserTradesIgnoresNonTradeExecutionReports() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");
    TestObserver<UserTrade> testObserver = streamingTradeService.getUserTrades(currencyPair).test();

    ObjectNode newOrder = (ObjectNode) executionReportFilled("ASTRUSDT");
    newOrder.put("x", "NEW");
    executionReportSubject.onNext(newOrder);
    executionReportSubject.onNext(executionReportFilled("ASTRUSDT"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
  }

  @Test
  void testGetFuturesUserTradesWithUnmappedSymbol() throws Exception {
    PublishSubject<JsonNode> tradeLiteSubject = PublishSubject.create();
    BinanceStreamingTradeService futuresTradeService =
        futuresTradeService(TRADE_LITE, tradeLiteSubject);

    FuturesContract contract = new FuturesContract("ZZZ/USDT/PERP");
    TestObserver<UserTrade> testObserver = futuresTradeService.getUserTrades(contract).test();

    tradeLiteSubject.onNext(tradeLite("OTHERUSDT"));
    tradeLiteSubject.onNext(tradeLite("ZZZUSDT"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
    UserTrade trade = testObserver.values().get(0);
    assertThat(trade.getInstrument()).isEqualTo(contract);
    assertThat(trade.getOriginalAmount()).isEqualByComparingTo("2");
    assertThat(trade.getPrice()).isEqualByComparingTo("100");
  }

  @Test
  void testGetFuturesUserTradesCoinMargined() throws Exception {
    PublishSubject<JsonNode> tradeLiteSubject = PublishSubject.create();
    BinanceStreamingTradeService futuresTradeService =
        futuresTradeService(TRADE_LITE, tradeLiteSubject);

    FuturesContract contract = new FuturesContract("BTC/USD/PERP");
    TestObserver<UserTrade> testObserver = futuresTradeService.getUserTrades(contract).test();

    tradeLiteSubject.onNext(tradeLite("BTCUSD_PERP"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
    assertThat(testObserver.values().get(0).getInstrument()).isEqualTo(contract);
  }

  @Test
  void testGetPositionChangesWithUnmappedSymbol() throws Exception {
    PublishSubject<JsonNode> accountUpdateSubject = PublishSubject.create();
    BinanceStreamingTradeService futuresTradeService =
        futuresTradeService(ACCOUNT_UPDATE, accountUpdateSubject);

    FuturesContract contract = new FuturesContract("ZZZ/USDT/PERP");
    TestObserver<OpenPosition> testObserver =
        futuresTradeService.getPositionChanges(contract).test();

    // one update holding an unmapped symbol first and the requested one second
    accountUpdateSubject.onNext(accountUpdate("UNKNOWNXYZ", "ZZZUSDT"));

    testObserver.assertNoErrors();
    testObserver.assertValueCount(1);
    OpenPosition position = testObserver.values().get(0);
    assertThat(position.getInstrument()).isEqualTo(contract);
    assertThat(position.getSize()).isEqualByComparingTo("1.5");
    assertThat(position.getPrice()).isEqualByComparingTo("50000");
    assertThat(position.getType()).isEqualTo(OpenPosition.Type.LONG);
  }

  @Test
  void testMatchesInstrument() {
    assertThat(
            BinanceStreamingTradeService.matchesInstrument("BTCUSDT", new CurrencyPair("BTC/USDT")))
        .isTrue();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSDT", new FuturesContract("BTC/USDT/PERP")))
        .isTrue();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSD_PERP", new FuturesContract("BTC/USD/PERP")))
        .isTrue();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSDT_250328", new FuturesContract("BTC/USDT/250328")))
        .isTrue();
    // the perpetual symbol must not match a delivery contract and vice versa
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSDT", new FuturesContract("BTC/USDT/250328")))
        .isFalse();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSDT_250328", new FuturesContract("BTC/USDT/PERP")))
        .isFalse();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSD_250328", new FuturesContract("BTC/USD/250328")))
        .isTrue();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument(
                "BTCUSD_PERP", new FuturesContract("BTC/USD/250328")))
        .isFalse();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument("btcusdt", new CurrencyPair("BTC/USDT")))
        .isTrue();
    assertThat(
            BinanceStreamingTradeService.matchesInstrument("ETHUSDT", new CurrencyPair("BTC/USDT")))
        .isFalse();
    assertThat(BinanceStreamingTradeService.matchesInstrument(null, new CurrencyPair("BTC/USDT")))
        .isFalse();
  }

  @Test
  void placeOrder_returnsZeroOnSuccess() throws Exception {
    BinanceUserTradeStreamingService tradeService = mock(BinanceUserTradeStreamingService.class);
    when(tradeService.isAuthorized()).thenReturn(true);
    when(tradeService.subscribeChannel(anyString(), eq("order.place"), any()))
        .thenReturn(Observable.just(mapper.readTree("{\"status\":200,\"result\":{}}")));
    streamingTradeService.setBinanceUserTradeStreamingService(tradeService);

    streamingTradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("0");
  }

  @Test
  void placeOrder_returnsErrorCodeAsString() throws Exception {
    BinanceUserTradeStreamingService tradeService = mock(BinanceUserTradeStreamingService.class);
    when(tradeService.isAuthorized()).thenReturn(true);
    when(tradeService.subscribeChannel(anyString(), eq("order.place"), any()))
        .thenReturn(
            Observable.just(
                mapper.readTree(
                    "{\"status\":400,\"error\":{\"code\":-2010,"
                        + "\"msg\":\"Account has insufficient balance\"}}")));
    streamingTradeService.setBinanceUserTradeStreamingService(tradeService);

    streamingTradeService
        .placeLimitOrder(limitOrder())
        .test()
        .assertComplete()
        .assertValue("-2010");
  }

  @Test
  void placeOrder_returnsErrorMessageWhenCodeIsMissing() throws Exception {
    BinanceUserTradeStreamingService tradeService = mock(BinanceUserTradeStreamingService.class);
    when(tradeService.isAuthorized()).thenReturn(true);
    when(tradeService.subscribeChannel(anyString(), eq("order.place"), any()))
        .thenReturn(
            Observable.just(
                mapper.readTree("{\"status\":400,\"error\":{\"msg\":\"Insufficient balance\"}}")));
    streamingTradeService.setBinanceUserTradeStreamingService(tradeService);

    streamingTradeService
        .placeLimitOrder(limitOrder())
        .test()
        .assertComplete()
        .assertValue("Insufficient balance");
  }

  @Test
  void placeOrder_returnsMinusOneWhenErrorIsMissing() throws Exception {
    BinanceUserTradeStreamingService tradeService = mock(BinanceUserTradeStreamingService.class);
    when(tradeService.isAuthorized()).thenReturn(true);
    when(tradeService.subscribeChannel(anyString(), eq("order.place"), any()))
        .thenReturn(Observable.just(mapper.readTree("{\"status\":400}")));
    streamingTradeService.setBinanceUserTradeStreamingService(tradeService);

    streamingTradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("-1");
  }

  private LimitOrder limitOrder() {
    return new LimitOrder(
        Order.OrderType.BID,
        new BigDecimal("1"),
        CurrencyPair.BTC_USDT,
        "1",
        new Date(),
        new BigDecimal("100"));
  }

  private JsonNode executionReportFilled(String symbol) throws Exception {
    try (InputStream stream = getClass().getResourceAsStream("executionReportFilled.json")) {
      ObjectNode event = (ObjectNode) mapper.readTree(stream).get("event");
      event.put("s", symbol);
      return event;
    }
  }

  private BinanceStreamingTradeService futuresTradeService(
      BinanceWebSocketTypes channel, PublishSubject<JsonNode> subject) {
    BinanceUserDataFutureStreamingService futureStreamingService =
        mock(BinanceUserDataFutureStreamingService.class);
    when(futureStreamingService.isSocketOpen()).thenReturn(true);
    when(futureStreamingService.subscribeChannel(any())).thenReturn(PublishSubject.create());
    when(futureStreamingService.subscribeChannel(channel)).thenReturn(subject);
    when(binanceExchange.isFuturesEnabled()).thenReturn(true);

    BinanceStreamingTradeService service =
        new BinanceStreamingTradeService(
            binanceExchange, futureStreamingService, null, null, new ResilienceRegistries());
    service.openSubscriptions();
    return service;
  }

  private JsonNode tradeLite(String symbol) throws Exception {
    return mapper.readTree(
        "{\"e\":\"TRADE_LITE\",\"E\":\"1721895408092\",\"T\":1721895408214,"
            + "\"s\":\""
            + symbol
            + "\",\"q\":\"2\",\"p\":\"100\",\"m\":false,\"c\":\"client-1\","
            + "\"S\":\"BUY\",\"L\":\"100\",\"l\":\"2\",\"t\":3514,\"i\":8886774}");
  }

  private JsonNode accountUpdate(String... symbols) throws Exception {
    StringBuilder positions = new StringBuilder();
    for (String symbol : symbols) {
      if (positions.length() > 0) {
        positions.append(',');
      }
      positions
          .append("{\"s\":\"")
          .append(symbol)
          .append("\",\"pa\":\"1.5\",\"ep\":\"50000\",\"bep\":\"50000\",\"cr\":\"0\",")
          .append("\"up\":\"10\",\"mt\":\"cross\",\"iw\":\"0\",\"ps\":\"BOTH\"}");
    }
    return mapper.readTree(
        "{\"e\":\"ACCOUNT_UPDATE\",\"E\":\"1564745798939\",\"T\":1564745798938,"
            + "\"a\":{\"m\":\"ORDER\",\"B\":[],\"P\":["
            + positions
            + "]}}");
  }
}
