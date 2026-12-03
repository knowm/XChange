package info.bitrich.xchangestream.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.gateio.config.Config;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import info.bitrich.xchangestream.gateio.dto.response.orderbook.GateioOrderBookV2Notification;
import info.bitrich.xchangestream.gateio.dto.response.orderbook.OrderBookV2Response;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.GateioSingleUserTradeNotification;
import info.bitrich.xchangestream.gateio.dto.response.usertrade.UserTradePayload;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.UserTrade;

class GateioStreamingAdaptersTest {

  private final ObjectMapper objectMapper = Config.getInstance().getObjectMapper();

  @Test
  void spot_obu_snapshot_orders_carry_the_currency_pair() throws Exception {
    GateioOrderBookV2Notification notification = readSpotOrderBook("spot.obu.snapshot.json");

    OrderBook orderBook = GateioStreamingAdapters.toOrderBookV2(notification);

    CurrencyPair expected = new CurrencyPair("SOL", "USDT");
    assertThat(orderBook.getBids()).hasSize(notification.getResult().getBids().size());
    LimitOrder bestBid = orderBook.getBids().get(0);
    LimitOrder bestAsk = orderBook.getAsks().get(0);
    assertThat(bestBid.getInstrument()).isEqualTo(expected);
    assertThat(bestAsk.getInstrument()).isEqualTo(expected);
  }

  @Test
  void spot_obu_response_resolves_no_instrument_for_a_malformed_stream_name() {
    OrderBookV2Response response = new OrderBookV2Response();
    response.setStreamName("ob.BTCUSDT.100");

    assertThat(response.getInstrument()).isNull();
  }

  @Test
  void spot_user_trade_fee_paid_in_gate_token() {
    // a real spot.usertrades payload for an account with GT deduction enabled: `fee` is zero in
    // the traded currency, the fee actually charged is in `gt_fee` and denominated in GT
    UserTradePayload payload = new UserTradePayload();
    payload.setId(6068789332L);
    payload.setOrderId(381064942553L);
    payload.setCurrencyPair(new CurrencyPair("SOL", "USDT"));
    payload.setTimeMs(Instant.ofEpochMilli(1796270981634L));
    payload.setSide(OrderType.BID);
    payload.setAmount(new BigDecimal("0.07"));
    payload.setPrice(new BigDecimal("71.29"));
    payload.setFee(BigDecimal.ZERO);
    payload.setFeeCurrency(Currency.SOL);
    payload.setGtFee(new BigDecimal("0.00062204019607843137"));

    UserTrade userTrade =
        GateioStreamingAdapters.toUserTrade(
            GateioSingleUserTradeNotification.builder().result(payload).build());

    assertThat(userTrade.getFeeAmount()).isEqualByComparingTo("0.00062204019607843137");
    assertThat(userTrade.getFeeCurrency()).isEqualTo(Currency.GT);
  }

  @Test
  void spot_user_trade_fee_without_gate_token_deduction_is_unchanged() {
    UserTradePayload payload = new UserTradePayload();
    payload.setId(6068789332L);
    payload.setOrderId(381064942553L);
    payload.setCurrencyPair(CurrencyPair.BTC_USDT);
    payload.setTimeMs(Instant.ofEpochMilli(1691702286356L));
    payload.setSide(OrderType.ASK);
    payload.setAmount(new BigDecimal("0.00005"));
    payload.setPrice(new BigDecimal("29447.2"));
    payload.setFee(new BigDecimal("0.00294472"));
    payload.setFeeCurrency(Currency.USDT);
    payload.setGtFee(BigDecimal.ZERO);

    UserTrade userTrade =
        GateioStreamingAdapters.toUserTrade(
            GateioSingleUserTradeNotification.builder().result(payload).build());

    assertThat(userTrade.getFeeAmount()).isEqualByComparingTo("0.00294472");
    assertThat(userTrade.getFeeCurrency()).isEqualTo(Currency.USDT);
  }

  private GateioOrderBookV2Notification readSpotOrderBook(String resourceName) throws IOException {
    GateioWsNotification notification =
        objectMapper.readValue(
            getClass().getClassLoader().getResourceAsStream(resourceName),
            GateioWsNotification.class);
    return (GateioOrderBookV2Notification) notification;
  }
}
