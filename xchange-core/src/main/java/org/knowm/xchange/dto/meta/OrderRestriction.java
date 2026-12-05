package org.knowm.xchange.dto.meta;

/**
 * A restriction the exchange places on orders for an instrument while it is still tradable. This is
 * orthogonal to {@link InstrumentStatus}: e.g. an OKX instrument in {@code post_only} state is
 * {@link InstrumentStatus#TRADING} with {@link #POST_ONLY}. The exchange's original, uninterpreted
 * status value is always kept in {@link InstrumentMetaData#statusRaw}.
 *
 * <p>Examples of raw values subsumed by each constant:
 *
 * <ul>
 *   <li>{@link #CANCEL_ONLY} — Binance {@code CANCEL_ONLY}, Kraken {@code cancel_only}
 *   <li>{@link #POST_ONLY} — OKX {@code post_only}, Kraken {@code post_only}, Kraken futures {@code
 *       postOnly}
 *   <li>{@link #LIMIT_ONLY} — Kraken {@code limit_only}
 *   <li>{@link #REDUCE_ONLY} — Bitget futures {@code limit_open}, Kraken {@code reduce_only}
 *   <li>{@link #BUY_ONLY} — Gate spot {@code buyable}
 *   <li>{@link #SELL_ONLY} — Gate spot {@code sellable}
 * </ul>
 */
public enum OrderRestriction {
  /** Only order cancellation is allowed; no new orders may be placed. */
  CANCEL_ONLY,
  /** Only maker (post-only) orders are accepted. */
  POST_ONLY,
  /** Only limit orders are accepted; market orders are rejected. */
  LIMIT_ONLY,
  /** Orders may only reduce an existing position, never open or increase one. */
  REDUCE_ONLY,
  /** Only buy orders are allowed. */
  BUY_ONLY,
  /** Only sell orders are allowed. */
  SELL_ONLY
}
