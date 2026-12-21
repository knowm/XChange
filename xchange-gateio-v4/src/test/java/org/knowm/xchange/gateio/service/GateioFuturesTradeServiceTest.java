package org.knowm.xchange.gateio.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.gateio.GateioExchange;
import org.knowm.xchange.gateio.GateioExchangeWiremock;
import org.knowm.xchange.gateio.dto.GateioExchangeType;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.params.DefaultCancelOrderByInstrumentAndIdParams;

class GateioFuturesTradeServiceTest extends GateioExchangeWiremock {

  static GateioTradeService gateioTradeService;
  static Instrument btcUsdtPerp = new FuturesContract("BTC/USDT/PERP");

  @BeforeAll
  static void setup() {
    ExchangeSpecification exSpec = exchange.getExchangeSpecification();
    exSpec.setExchangeSpecificParametersItem(
        GateioExchange.EXCHANGE_TYPE, GateioExchangeType.FUTURES);

    // Use a custom exchange class to allow setting metadata
    TestGateioExchange testExchange = new TestGateioExchange();
    testExchange.applySpecification(exSpec);
    exchange = testExchange;
    gateioTradeService = (GateioTradeService) exchange.getTradeService();

    // Mock metadata for contract value
    Map<Instrument, InstrumentMetaData> instruments = new HashMap<>();
    instruments.put(
        btcUsdtPerp, InstrumentMetaData.builder().contractValue(new BigDecimal("0.0001")).build());
    ((TestGateioExchange) exchange)
        .setExchangeMetaData(new ExchangeMetaData(instruments, null, null, null, null));
  }

  @Test
  void place_futures_limit_order() throws Exception {
    LimitOrder limitOrder =
        new LimitOrder.Builder(OrderType.BID, btcUsdtPerp)
            .limitPrice(new BigDecimal("50000"))
            .originalAmount(BigDecimal.ONE)
            .userReference("t-futures-limit-order")
            .build();

    String orderId = gateioTradeService.placeLimitOrder(limitOrder);
    assertThat(orderId).isEqualTo("12345678");
  }

  @Test
  void place_futures_market_order() throws Exception {
    MarketOrder marketOrder =
        new MarketOrder.Builder(OrderType.ASK, btcUsdtPerp)
            .originalAmount(BigDecimal.ONE)
            .userReference("t-futures-market-order")
            .build();

    String orderId = gateioTradeService.placeMarketOrder(marketOrder);
    assertThat(orderId).isEqualTo("87654321");
  }

  @Test
  void cancel_futures_order() throws Exception {
    boolean cancelled =
        gateioTradeService.cancelOrder(
            new DefaultCancelOrderByInstrumentAndIdParams(btcUsdtPerp, "15675394"));

    assertThat(cancelled).isTrue();
  }

  @Test
  void change_futures_order() throws Exception {
    LimitOrder limitOrder =
        new LimitOrder.Builder(OrderType.BID, btcUsdtPerp)
            .id("15675394")
            .originalAmount(BigDecimal.ONE)
            .limitPrice(new BigDecimal("50000"))
            .build();

    String orderId = gateioTradeService.changeOrder(limitOrder);
    assertThat(orderId).isEqualTo("15675394");
  }

  @Test
  void get_open_positions_returns_both_hedge_sides() throws Exception {
    var positions = gateioTradeService.getOpenPositions().getOpenPositions();

    assertThat(positions).hasSize(2);
    assertThat(positions.get(0).getInstrument()).isEqualTo(btcUsdtPerp);
    assertThat(positions.get(0).getType())
        .isEqualTo(org.knowm.xchange.dto.account.OpenPosition.Type.LONG);
    assertThat(positions.get(0).getSize()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(positions.get(0).getUnRealisedPnl()).isEqualByComparingTo(new BigDecimal("100"));
    assertThat(positions.get(1).getType())
        .isEqualTo(org.knowm.xchange.dto.account.OpenPosition.Type.SHORT);
    assertThat(positions.get(1).getSize()).isEqualByComparingTo(new BigDecimal("0.5"));
  }

  @Test
  void list_futures_positions_by_instrument() throws Exception {
    var positions = gateioTradeService.listFuturesPositions(btcUsdtPerp);

    assertThat(positions).hasSize(3);
    assertThat(positions.get(0).getMode()).isEqualTo("dual_long");
    assertThat(positions.get(1).getMode()).isEqualTo("dual_short");
    assertThat(positions.get(2).getSize()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void list_futures_positions_by_instrument_other_settle() throws Exception {
    var positions = gateioTradeService.listFuturesPositions(new FuturesContract("BTC/USD/PERP"));

    assertThat(positions).hasSize(3);
  }

  private static class TestGateioExchange extends GateioExchange {
    public void setExchangeMetaData(ExchangeMetaData exchangeMetaData) {
      this.exchangeMetaData = exchangeMetaData;
    }
  }
}
