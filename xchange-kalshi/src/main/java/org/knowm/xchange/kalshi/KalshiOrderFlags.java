package org.knowm.xchange.kalshi;

import org.knowm.xchange.dto.Order.IOrderFlags;

/** Order flags supported by Kalshi order placement. */
public enum KalshiOrderFlags implements IOrderFlags {

  /** Cancel any part of the order that does not fill immediately. */
  IMMEDIATE_OR_CANCEL,

  /** Fill the entire order immediately or cancel it. */
  FILL_OR_KILL,

  /** Reject the order instead of crossing the book. */
  POST_ONLY
}
