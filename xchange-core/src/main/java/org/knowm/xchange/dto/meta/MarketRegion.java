package org.knowm.xchange.dto.meta;

/**
 * Market region used to select a trading calendar.
 *
 * <p>An adapter that has no region to report, or for which the region is not applicable, must leave
 * {@code InstrumentMetaData.marketRegion} null. {@link #UNKNOWN} is for a non-empty region code
 * reported by the exchange that the adapter could not map.
 */
public enum MarketRegion {
  US,
  HK,
  KR,
  CN,
  TW,
  JP,
  UNKNOWN
}
