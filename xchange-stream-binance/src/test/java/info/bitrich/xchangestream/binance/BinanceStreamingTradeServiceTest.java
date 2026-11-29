package info.bitrich.xchangestream.binance;

import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.ACCOUNT_UPDATE;
import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.EXECUTION_REPORT;
import static info.bitrich.xchangestream.binance.dto.BaseBinanceWebSocketTransaction.BinanceWebSocketTypes.ORDER_TRADE_UPDATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.UserTrade;

class BinanceStreamingTradeServiceTest {

  private final ObjectMapper mapper = new ObjectMapper();
  private final BinanceExchange binanceExchange = mock(BinanceExchange.class);
  private final BinanceStreamingExchange exchange = mock(BinanceStreamingExchange.class);
  private final BinanceUserDataSpotStreamingService spotStreamingService = mock(
      BinanceUserDataSpotStreamingService.class);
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

    streamingTradeService = new BinanceStreamingTradeService(
        binanceExchange, null, spotStreamingService, null, new ResilienceRegistries());
    streamingTradeService.openSubscriptions();

    when(exchange.getStreamingTradeService()).thenReturn(streamingTradeService);
  }

  @Test
  void testGetOrderChangesPartiallyFilled() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");
    TestObserver<Order> testObserver = exchange.getStreamingTradeService().getOrderChanges(currencyPair).test();

    JsonNode node;
    try (InputStream stream = getClass().getResourceAsStream("executionReportPartiallyFilled.json")) {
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
    TestObserver<Order> testObserver = exchange.getStreamingTradeService().getOrderChanges(currencyPair).test();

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

    TestObserver<Order> testObserver = exchange.getStreamingTradeService().getOrderChanges(ethPair).test();

    JsonNode node;
    try (InputStream stream = getClass().getResourceAsStream("executionReportPartiallyFilled.json")) {
      node = mapper.readTree(stream);
    }
    executionReportSubject.onNext(node.get("event"));

    testObserver.assertNoValues();
    testObserver.assertNoErrors();
  }

  @Test
  void testGetUserTradesContinuesAfterUnmappedSymbol() throws Exception {
    CurrencyPair currencyPair = new CurrencyPair("ASTR/USDT");

    TestObserver<org.knowm.xchange.dto.trade.UserTrade> testObserver = streamingTradeService.getUserTrades(currencyPair)
        .test();

    JsonNode node;
    try (InputStream stream = getClass().getResourceAsStream("executionReportFilled.json")) {
      node = mapper.readTree(stream);
    }

    // First event: symbol is not present in the symbol mapping.
    JsonNode unmappedEvent = node.get("event").deepCopy();
    ((com.fasterxml.jackson.databind.node.ObjectNode) unmappedEvent).put("s", "UNKNOWNUSDT");
    executionReportSubject.onNext(unmappedEvent);

    // Second event: a mapped symbol.
    executionReportSubject.onNext(node.get("event"));

    testObserver.assertValueCount(1);
    testObserver.assertNoErrors();
    assertThat(testObserver.values().get(0).getInstrument()).isEqualTo(currencyPair);
  }

  @Test
  void testGetUserTradesWithUnmappedSymbol() throws Exception {
    CurrencyPair unmappedPair = new CurrencyPair("ZZZ/USDT");

    TestObserver<UserTrade> observer = streamingTradeService.getUserTrades(unmappedPair).test();

    JsonNode node;
    try (InputStream stream = getClass().getResourceAsStream("executionReportFilled.json")) {
      node = mapper.readTree(stream);
    }

    ObjectNode event = (ObjectNode) node.get("event").deepCopy();
    event.put("s", "ZZZUSDT");

    executionReportSubject.onNext(event);

    observer.assertValueCount(1);
    observer.assertNoErrors();
    assertThat(observer.values().get(0).getInstrument()).isEqualTo(unmappedPair);
  }

  @Test
  void testGetFuturesOrderChangesFilled() throws Exception {
    org.knowm.xchange.binance.BinanceAdapters.putSymbolMapping(
        "BTCUSDT", new CurrencyPair("BTC/USDT"));
    BinanceUserDataFutureStreamingService futureStreamingService = mock(BinanceUserDataFutureStreamingService.class);
    PublishSubject<JsonNode> orderTradeUpdateSubject = PublishSubject.create();
    when(futureStreamingService.isSocketOpen()).thenReturn(true);
    when(futureStreamingService.subscribeChannel(any())).thenReturn(PublishSubject.create());
    when(futureStreamingService.subscribeChannel(ORDER_TRADE_UPDATE))
        .thenReturn(orderTradeUpdateSubject);
    when(binanceExchange.isFuturesEnabled()).thenReturn(true);

    BinanceStreamingTradeService futuresTradeService = new BinanceStreamingTradeService(
        binanceExchange, futureStreamingService, null, null, new ResilienceRegistries());
    futuresTradeService.openSubscriptions();

    FuturesContract contract = new FuturesContract("BTC/USDT/PERP");
    TestObserver<Order> testObserver = futuresTradeService.getOrderChanges(contract).test();

    String json = "{\n"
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
  void testGetPositionChangesWithUnmappedSymbol() throws Exception {
    BinanceUserDataFutureStreamingService futureStreamingService = mock(BinanceUserDataFutureStreamingService.class);

    PublishSubject<JsonNode> accountUpdateSubject = PublishSubject.create();

    when(futureStreamingService.isSocketOpen()).thenReturn(true);
    when(futureStreamingService.subscribeChannel(any())).thenReturn(PublishSubject.create());
    when(futureStreamingService.subscribeChannel(ACCOUNT_UPDATE)).thenReturn(accountUpdateSubject);

    when(binanceExchange.isFuturesEnabled()).thenReturn(true);

    BinanceStreamingTradeService futuresTradeService = new BinanceStreamingTradeService(
        binanceExchange, futureStreamingService, null, null, new ResilienceRegistries());

    futuresTradeService.openSubscriptions();

    FuturesContract contract = new FuturesContract("BTC/USDT/PERP");

    TestObserver<OpenPosition> observer = futuresTradeService.getPositionChanges(contract).test();

    JsonNode unmappedEvent = mapper.readTree(
        """
            {
              "e": "ACCOUNT_UPDATE",
              "E": "123456789",
              "T": 123456789,
              "i": "test-account",
              "a": {
                "m": "ORDER",
                "B": [],
                "P": [
                  {
                    "s": "UNKNOWNXYZ",
                    "pa": "1.0",
                    "ep": "50000.0",
                    "bep": "50000.0",
                    "cr": "0",
                    "up": "10.0",
                    "mt": "cross",
                    "iw": "0",
                    "ps": "BOTH"
                  }
                ]
              }
            }
            """);

    JsonNode mappedEvent = mapper.readTree(
        """
            {
              "e": "ACCOUNT_UPDATE",
              "E": "123456790",
              "T": 123456790,
              "i": "test-account",
              "a": {
                "m": "ORDER",
                "B": [],
                "P": [
                  {
                    "s": "BTCUSDT",
                    "pa": "1.0",
                    "ep": "50000.0",
                    "bep": "50000.0",
                    "cr": "0",
                    "up": "10.0",
                    "mt": "cross",
                    "iw": "0",
                    "ps": "BOTH"
                  }
                ]
              }
            }
            """);

    accountUpdateSubject.onNext(unmappedEvent);
    accountUpdateSubject.onNext(mappedEvent);

    observer.assertValueCount(2);

    observer.assertNoErrors();

    OpenPosition unmappedPosition = observer.values().get(0);
    assertThat(unmappedPosition.getInstrument()).isEqualTo(contract);
    assertThat(unmappedPosition.getSize()).isEqualByComparingTo(BigDecimal.ZERO);

    OpenPosition mappedPosition = observer.values().get(1);
    assertThat(mappedPosition.getInstrument()).isEqualTo(contract);
    assertThat(mappedPosition.getSize()).isEqualByComparingTo(new BigDecimal("1.0"));
    assertThat(mappedPosition.getPrice()).isEqualByComparingTo(new BigDecimal("50000.0"));
  }
}
