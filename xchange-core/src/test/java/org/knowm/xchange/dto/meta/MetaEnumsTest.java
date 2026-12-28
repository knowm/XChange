package org.knowm.xchange.dto.meta;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MetaEnumsTest {

  @Test
  void shouldExposeExpectedInstrumentAssetClassValues() {
    assertThat(InstrumentAssetClass.values())
        .containsExactly(
            InstrumentAssetClass.CRYPTO,
            InstrumentAssetClass.EQUITY,
            InstrumentAssetClass.ETF,
            InstrumentAssetClass.INDEX,
            InstrumentAssetClass.COMMODITY,
            InstrumentAssetClass.FOREX,
            InstrumentAssetClass.PRE_IPO,
            InstrumentAssetClass.OTHER,
            InstrumentAssetClass.UNKNOWN);
  }

  @Test
  void shouldExposeExpectedMarketRegionValues() {
    assertThat(MarketRegion.values())
        .containsExactly(
            MarketRegion.US,
            MarketRegion.HK,
            MarketRegion.KR,
            MarketRegion.CN,
            MarketRegion.TW,
            MarketRegion.JP,
            MarketRegion.UNKNOWN);
  }
}
