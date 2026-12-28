package info.bitrich.xchangestream.okex;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper;
import io.reactivex.rxjava3.core.Observable;
import java.math.BigDecimal;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.trade.LimitOrder;

class OkexStreamingTradeServiceTest {

  private OkexPrivateStreamingService privateStreamingService;
  private OkexStreamingTradeService tradeService;
  private final ObjectMapper mapper = StreamingObjectMapperHelper.getObjectMapper();

  @BeforeEach
  void setUp() {
    privateStreamingService = mock(OkexPrivateStreamingService.class);
    when(privateStreamingService.isLoginDone()).thenReturn(true);
    tradeService =
        new OkexStreamingTradeService(
            privateStreamingService, mock(ExchangeMetaData.class), new ResilienceRegistries());
  }

  @Test
  void placeOrder_returnsZeroOnSuccess() throws Exception {
    givenPlaceResponse(
        "{\"code\":\"0\",\"msg\":\"\",\"data\":[{\"ordId\":\"1\","
            + "\"sCode\":\"0\",\"sMsg\":\"\"}]}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("0");
  }

  @Test
  void placeOrder_returnsErrorCodeAsString() throws Exception {
    givenPlaceResponse(
        "{\"code\":\"1\",\"msg\":\"Operation failed\",\"data\":[{\"sCode\":\"51008\","
            + "\"sMsg\":\"Order failed due to insufficient balance\"}]}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("51008");
  }

  @Test
  void placeOrder_returnsPerOrderErrorCodeWhenTopLevelCodeIsZero() throws Exception {
    givenPlaceResponse(
        "{\"code\":\"0\",\"msg\":\"\",\"data\":[{\"sCode\":\"51008\","
            + "\"sMsg\":\"Order failed due to insufficient balance\"}]}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("51008");
  }

  @Test
  void placeOrder_returnsTopLevelErrorCodeWhenDataIsEmpty() throws Exception {
    givenPlaceResponse("{\"code\":\"50001\",\"msg\":\"Operation failed\",\"data\":[]}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("50001");
  }

  @Test
  void placeOrder_returnsErrorMessageWhenCodeIsMissing() throws Exception {
    givenPlaceResponse("{\"msg\":\"Operation failed\",\"data\":[{\"sMsg\":\"Order failed\"}]}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("Order failed");
  }

  @Test
  void placeOrder_returnsMinusOneWhenErrorIsMissing() throws Exception {
    givenPlaceResponse("{}");

    tradeService.placeLimitOrder(limitOrder()).test().assertComplete().assertValue("-1");
  }

  private void givenPlaceResponse(String json) throws Exception {
    JsonNode node = mapper.readTree(json);
    when(privateStreamingService.subscribeChannel(
            anyString(), eq(OkexPrivateStreamingService.PLACE_ORDER), any()))
        .thenReturn(Observable.just(node));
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
}
