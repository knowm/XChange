package org.knowm.xchange.dto.meta;

/**
 * Exchange-agnostic trading status of an instrument, normalising the many different status values
 * returned by exchange APIs. The exchange's original, uninterpreted value is always kept in {@link
 * InstrumentMetaData#statusRaw}, so no information is lost by this mapping.
 *
 * <p>Examples of raw values subsumed by each constant:
 *
 * <ul>
 *   <li>{@link #PENDING_LISTING} — Bybit {@code PreLaunch}/{@code PendingOpen}, Gate {@code
 *       prelaunch}, OKX {@code preopen}, HTX {@code pre-online}/{@code not-online}, Bitget {@code
 *       GRAY}
 *   <li>{@link #TRADING} — Binance {@code TRADING}, OKX {@code live}, Bybit {@code Trading}, Bitget
 *       {@code ONLINE}, Gate {@code trading}/{@code tradable}, Kraken {@code online}, HTX {@code
 *       online}
 *   <li>{@link #HALTED} — Bitget {@code HALT}, Gate {@code circuit_breaker}, Kraken futures {@code
 *       suspended}, HTX {@code suspend}
 *   <li>{@link #DELISTING} — Binance futures {@code SETTLING}/{@code PRE_SETTLE}, Gate futures
 *       {@code delisting} (or {@code trading} with {@code in_delisting}), OKX {@code
 *       settling}/{@code delivering}/{@code delisting}
 *   <li>{@link #DELISTED} — Bitget {@code OFFLINE}, Gate {@code delisted}, HTX {@code offline},
 *       Binance {@code DELISTED}
 *   <li>{@link #EXPIRED} — Bybit {@code Closed} (expired contract) and {@code Delivering}, Kraken
 *       futures {@code isExpired}
 *   <li>{@link #UNKNOWN} — a reported value this library could not map, e.g. Kraken {@code
 *       work_in_progress}/{@code maintenance}, HTX {@code unknown}/{@code transfer-board}/{@code
 *       fuse}, Bybit {@code Settling}
 * </ul>
 */
public enum InstrumentStatus {
  /** The instrument has been announced but is not open for trading yet. */
  PENDING_LISTING,
  /** The instrument is open for trading. */
  TRADING,
  /** Trading is temporarily halted by the exchange. */
  HALTED,
  /** The instrument is being wound down: new orders restricted, closing positions. */
  DELISTING,
  /** The instrument has been removed from the exchange. */
  DELISTED,
  /** The instrument (e.g. a futures contract) reached its expiration. */
  EXPIRED,
  /**
   * The exchange reported a status that this library could not map. An exchange whose API carries
   * no status at all must leave {@code status} null instead of mapping it here: {@link
   * InstrumentMetaData#isTradable()} reads exactly that difference, treating an unreported status
   * as tradable while an unmapped one is not.
   */
  UNKNOWN
}
