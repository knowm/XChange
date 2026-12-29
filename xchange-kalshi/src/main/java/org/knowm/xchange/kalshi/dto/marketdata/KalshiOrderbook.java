package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/**
 * Kalshi order book. Each level is a {@code [price, count]} pair with the price in dollars. Kalshi
 * books only contain resting buy orders: {@code yes_dollars} are YES bids and {@code no_dollars}
 * are NO bids (which are equivalent to YES asks at {@code 1 - noPrice}). Levels are sorted
 * ascending by price, so the best bid of each side is the last element.
 */
@Data
@Builder
@Jacksonized
public class KalshiOrderbook {

  @JsonProperty("yes_dollars")
  private List<List<BigDecimal>> yesBids;

  @JsonProperty("no_dollars")
  private List<List<BigDecimal>> noBids;
}
