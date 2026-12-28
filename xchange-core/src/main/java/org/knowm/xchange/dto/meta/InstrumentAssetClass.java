package org.knowm.xchange.dto.meta;

/**
 * Exchange-agnostic asset class of an instrument.
 *
 * <p>An adapter with no classification to report must leave {@code InstrumentMetaData.assetClass}
 * null. {@link #UNKNOWN} is for a non-empty value reported by the exchange that the adapter could
 * not map. {@link #OTHER} is for a recognised category outside this list (for example bonds).
 */
public enum InstrumentAssetClass {
  CRYPTO,
  EQUITY,
  ETF,
  INDEX,
  COMMODITY,
  FOREX,
  PRE_IPO,
  OTHER,
  UNKNOWN
}
