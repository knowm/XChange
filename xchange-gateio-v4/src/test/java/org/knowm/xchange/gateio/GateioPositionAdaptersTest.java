package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.gateio.dto.trade.GateioFuturesPositionResponse;

class GateioPositionAdaptersTest {

  private static final BigDecimal CONTRACT_VALUE = new BigDecimal("0.0001");

  private GateioFuturesPositionResponse.GateioFuturesPositionResponseBuilder base() {
    return GateioFuturesPositionResponse.builder()
        .contract(new FuturesContract(CurrencyPair.BTC_USDT, "PERP"))
        .entryPrice(new BigDecimal("40000"))
        .liqPrice(new BigDecimal("1000"))
        .unrealisedPnl(new BigDecimal("12.5"))
        .posMarginMode("cross")
        .leverage(new BigDecimal("0"))
        .openTime(Instant.ofEpochSecond(1628000000L))
        .updateTime(Instant.ofEpochSecond(1628736848L));
  }

  @Test
  void singleNegativeSizeIsShort() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(
            base().mode("single").size(new BigDecimal("-10000")).build(), CONTRACT_VALUE);

    assertThat(position.getType()).isEqualTo(OpenPosition.Type.SHORT);
    assertThat(position.getSize()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(position.getInstrument()).isEqualTo(new FuturesContract("BTC/USDT/PERP"));
    assertThat(position.getPrice()).isEqualByComparingTo(new BigDecimal("40000"));
    assertThat(position.getLiquidationPrice()).isEqualByComparingTo(new BigDecimal("1000"));
    assertThat(position.getUnRealisedPnl()).isEqualByComparingTo(new BigDecimal("12.5"));
    assertThat(position.getMarginMode()).isEqualTo(OpenPosition.MarginMode.CROSS);
    assertThat(position.getCreatedAt()).isEqualTo(Instant.ofEpochSecond(1628000000L));
    assertThat(position.getUpdatedAt()).isEqualTo(Instant.ofEpochSecond(1628736848L));
  }

  @Test
  void dualShortWithPositiveSizeIsShort() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(
            base().mode("dual_short").size(new BigDecimal("5000")).build(), CONTRACT_VALUE);

    assertThat(position.getType()).isEqualTo(OpenPosition.Type.SHORT);
    assertThat(position.getSize()).isEqualByComparingTo(new BigDecimal("0.5"));
  }

  @Test
  void dualLongWithZeroSizeIsLong() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(
            base().mode("dual_long").size(BigDecimal.ZERO).build(), CONTRACT_VALUE);

    assertThat(position.getType()).isEqualTo(OpenPosition.Type.LONG);
    assertThat(position.getSize()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void nullContractValueLeavesSizeInContracts() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(
            base().mode("single").size(new BigDecimal("-10000")).build(), null);

    assertThat(position.getType()).isEqualTo(OpenPosition.Type.SHORT);
    assertThat(position.getSize()).isEqualByComparingTo(new BigDecimal("10000"));
  }

  @Test
  void nullSizeIsZero() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(base().mode("single").build(), CONTRACT_VALUE);

    assertThat(position.getType()).isEqualTo(OpenPosition.Type.LONG);
    assertThat(position.getSize()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void liquidationPriceFallsBackToLiquidationPriceField() {
    OpenPosition position =
        GateioAdapters.toOpenPosition(
            base()
                .mode("single")
                .size(BigDecimal.ONE)
                .liqPrice(null)
                .liquidationPrice(new BigDecimal("777"))
                .build(),
            CONTRACT_VALUE);

    assertThat(position.getLiquidationPrice()).isEqualByComparingTo(new BigDecimal("777"));
  }

  @Test
  void isolatedModeFallsBackToLeverageWhenPosMarginModeAbsent() {
    OpenPosition isolated =
        GateioAdapters.toOpenPosition(
            base()
                .mode("single")
                .size(BigDecimal.ONE)
                .posMarginMode(null)
                .leverage(new BigDecimal("10"))
                .build(),
            CONTRACT_VALUE);

    assertThat(isolated.getMarginMode()).isEqualTo(OpenPosition.MarginMode.ISOLATED);
  }
}
