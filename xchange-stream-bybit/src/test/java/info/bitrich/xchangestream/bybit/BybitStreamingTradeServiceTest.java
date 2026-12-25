package info.bitrich.xchangestream.bybit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper;
import io.reactivex.rxjava3.core.Observable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.bybit.BybitExchange;
import org.knowm.xchange.bybit.dto.BybitCategory;
import org.knowm.xchange.bybit.dto.trade.BybitCancelOrderParams;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.instrument.Instrument;

class BybitStreamingTradeServiceTest {

  private BybitUserDataStreamingService userDataStreamingService;
  private BybitUserTradeStreamingService userTradeStreamingService;
  private BybitStreamingTradeService tradeService;
  private final ObjectMapper mapper = StreamingObjectMapperHelper.getObjectMapper();

  @BeforeEach
  void setUp() {
    ExchangeSpecification specification = new BybitExchange().getDefaultExchangeSpecification();
    specification.setApiKey("api-key");
    specification.setSecretKey("api-secret");
    BybitExchange exchange = mock(BybitExchange.class);
    when(exchange.getExchangeSpecification()).thenReturn(specification);

    userDataStreamingService = mock(BybitUserDataStreamingService.class);
    userTradeStreamingService = mock(BybitUserTradeStreamingService.class);
    tradeService =
        new BybitStreamingTradeService(
            userDataStreamingService,
            userTradeStreamingService,
            new ResilienceRegistries(),
            exchange);
  }

  @Test
  void placeOrder_returnsZeroOnSuccess() throws Exception {
    givenOrderPlaceResponse("{\"retCode\":0,\"retMsg\":\"OK\"}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("0");
  }

  @Test
  void placeOrder_returnsErrorCodeAsString() throws Exception {
    givenOrderPlaceResponse("{\"retCode\":10001,\"retMsg\":\"Invalid request\"}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("10001");
  }

  @Test
  void placeOrder_returnsErrorMessageWhenCodeIsMissing() throws Exception {
    givenOrderPlaceResponse("{\"retMsg\":\"Insufficient balance\"}");

    tradeService
        .placeLimitOrder(limitOrder())
        .test()
        .assertComplete()
        .assertValue("Insufficient balance");
  }

  @Test
  void placeOrder_returnsMinusOneWhenErrorIsMissing() throws Exception {
    givenOrderPlaceResponse("{}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("-1");
  }

  @Test
  void batchChangeOrder_returnsPerOrderResultStrings() throws Exception {
    givenBatchResponse(
        BybitUserTradeStreamingService.BATCH_ORDER_CHANGE,
        "{\"retCode\":0,\"retMsg\":\"OK\",\"retExtInfo\":{\"list\":["
            + "{\"code\":\"0\",\"msg\":\"OK\"},"
            + "{\"code\":\"10001\",\"msg\":\"Invalid\"}]}}");

    List<String> result =
        tradeService.batchChangeOrder(List.of(limitOrder())).blockingGet();

    assertThat(result).containsExactly("0", "10001");
  }

  @Test
  void batchChangeOrder_returnsMessageOrMinusOneForItemsWithoutCode() throws Exception {
    givenBatchResponse(
        BybitUserTradeStreamingService.BATCH_ORDER_CHANGE,
        "{\"retCode\":0,\"retMsg\":\"OK\",\"retExtInfo\":{\"list\":["
            + "{\"msg\":\"Insufficient balance\"},{}]}}");

    List<String> result =
        tradeService.batchChangeOrder(List.of(limitOrder())).blockingGet();

    assertThat(result).containsExactly("Insufficient balance", "-1");
  }

  @Test
  void batchChangeOrder_returnsOverallErrorString() throws Exception {
    givenBatchResponse(
        BybitUserTradeStreamingService.BATCH_ORDER_CHANGE,
        "{\"retCode\":10001,\"retMsg\":\"Invalid request\"}");

    List<String> result =
        tradeService.batchChangeOrder(List.of(limitOrder())).blockingGet();

    assertThat(result).containsExactly("10001");
  }

  @Test
  void batchCancelOrder_returnsPerOrderResultStrings() throws Exception {
    givenBatchResponse(
        BybitUserTradeStreamingService.BATCH_ORDER_CANCEL,
        "{\"retCode\":0,\"retMsg\":\"OK\",\"retExtInfo\":{\"list\":["
            + "{\"code\":\"0\",\"msg\":\"OK\"},{\"msg\":\"Order not found\"}]}}");

    List<String> result =
        tradeService
            .batchCancelOrder(
                List.of(
                    new BybitCancelOrderParams(CurrencyPair.BTC_USDT, "1", null)))
            .blockingGet();

    assertThat(result).containsExactly("0", "Order not found");
  }

  @Test
  void batchCancelOrder_returnsOverallErrorMessage() throws Exception {
    givenBatchResponse(
        BybitUserTradeStreamingService.BATCH_ORDER_CANCEL,
        "{\"retMsg\":\"Insufficient balance\"}");

    List<String> result =
        tradeService
            .batchCancelOrder(
                List.of(
                    new BybitCancelOrderParams(CurrencyPair.BTC_USDT, "1", null)))
            .blockingGet();

    assertThat(result).containsExactly("Insufficient balance");
  }

  private void givenBatchResponse(String channel, String json) throws Exception {
    when(userTradeStreamingService.subscribeChannel(eq(channel), anyString(), anyString(), any()))
        .thenReturn(Observable.just(mapper.readTree(json)));
  }

  private void givenOrderPlaceResponse(String json) throws Exception {
    when(userTradeStreamingService.subscribeChannel(
            eq(BybitUserTradeStreamingService.ORDER_CREATE), any(), anyString(), any()))
        .thenReturn(Observable.just(mapper.readTree(json)));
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

  private void givenOrderChanges() throws Exception {
    JsonNode jsonNode =
        mapper.readTree(
            ClassLoader.getSystemClassLoader()
                .getResourceAsStream("orderChangeSpotResponse.json5"));
    when(userDataStreamingService.subscribeChannel("order")).thenReturn(Observable.just(jsonNode));
    when(userDataStreamingService.subscribeChannel("order.spot"))
        .thenReturn(Observable.just(jsonNode));
  }

  @Test
  void getOrderChangesWithoutCategoryArgument_shouldSubscribeToTheAllCategoriesTopic()
      throws Exception {
    givenOrderChanges();

    List<Order> orders = tradeService.getOrderChanges(CurrencyPair.XRP_USDT).toList().blockingGet();

    verify(userDataStreamingService).subscribeChannel("order");
    assertThat(orders).hasSize(1);
    assertThat(orders.get(0).getInstrument()).isEqualTo(CurrencyPair.XRP_USDT);
  }

  @Test
  void getOrderChangesWithCategoryArgument_shouldSubscribeToTheCategorisedTopic() throws Exception {
    givenOrderChanges();

    List<Order> orders =
        tradeService
            .getOrderChanges(CurrencyPair.XRP_USDT, BybitCategory.SPOT)
            .toList()
            .blockingGet();

    verify(userDataStreamingService).subscribeChannel("order.spot");
    assertThat(orders).hasSize(1);
  }

  @Test
  void getOrderChangesWithoutInstrument_shouldEmitEveryInstrument() throws Exception {
    givenOrderChanges();

    List<Order> orders = tradeService.getOrderChanges((Instrument) null).toList().blockingGet();

    assertThat(orders).hasSize(2);
    assertThat(orders).extracting(Order::getInstrument).contains(CurrencyPair.XRP_USDT);
  }

  @Test
  void getOrderChangesWithUnknownInstrument_shouldEmitNothing() throws Exception {
    givenOrderChanges();

    List<Order> orders = tradeService.getOrderChanges(CurrencyPair.ETH_USDT).toList().blockingGet();

    assertThat(orders).isEmpty();
  }
}
