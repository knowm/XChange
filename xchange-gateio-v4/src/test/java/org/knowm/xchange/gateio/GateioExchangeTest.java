package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;

class GateioExchangeTest extends GateioExchangeWiremock {

  @Test
  void metadata_present() {
    InstrumentMetaData expected =
        InstrumentMetaData.builder()
            .tradingFee(new BigDecimal("0.2"))
            .minimumAmount(new BigDecimal("0.0001"))
            .counterMinimumAmount(BigDecimal.ONE)
            .volumeScale(4)
            .priceScale(1)
            .amountStepSize(new BigDecimal("0.0001"))
            .priceStepSize(new BigDecimal("0.1"))
            .marketOrderEnabled(true)
            .status(InstrumentStatus.TRADING)
            .statusRaw("tradable")
            .listingDate(Instant.EPOCH)
            .build();

    InstrumentMetaData actual =
        exchange.getExchangeMetaData().getInstruments().get(CurrencyPair.BTC_USDT);

    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void metadata_coversEveryPairTheExchangeReported() {
    InstrumentMetaData actual =
        exchange.getExchangeMetaData().getInstruments().get(new CurrencyPair("ACE/USDT"));

    assertThat(actual).isNotNull();
    assertThat(actual.getAmountStepSize()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(actual.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.00001"));
  }
}
