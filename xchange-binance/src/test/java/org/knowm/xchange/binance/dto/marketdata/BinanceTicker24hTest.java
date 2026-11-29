package org.knowm.xchange.binance.dto.marketdata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BinanceTicker24hTest {

  @Test
  void shouldAcceptSpotPairsIncludingUsdQuotedPairs() {
    assertTrue(createTicker("BTCUSDT").isValid());
    assertTrue(createTicker("BTCUSD").isValid());
    assertTrue(createTicker("BTCFDUSD").isValid());
    assertTrue(createTicker("ETHFDUSD").isValid());
  }

  @Test
  void shouldRejectCoinMFuturesSymbols() {
    assertFalse(createTicker("BTCUSD_PERP").isValid());
    assertFalse(createTicker("BTCUSD_260327").isValid());
  }

  @Test
  void shouldRejectMissingSymbol() {
    assertFalse(createTicker(null).isValid());
  }

  private BinanceTicker24h createTicker(String symbol) {
    return BinanceTicker24h.builder().symbol(symbol).build();
  }
}
