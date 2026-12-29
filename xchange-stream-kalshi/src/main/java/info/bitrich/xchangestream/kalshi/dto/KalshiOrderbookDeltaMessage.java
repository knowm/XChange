package info.bitrich.xchangestream.kalshi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/** Payload of an {@code orderbook_delta} websocket message. */
@Data
@Builder
@Jacksonized
public class KalshiOrderbookDeltaMessage {

  @JsonProperty("market_ticker")
  private String marketTicker;

  /** Price of the changed level in dollars, on the side given by {@link #getSide()}. */
  @JsonProperty("price_dollars")
  private BigDecimal price;

  /** Signed change of the resting contract count at this level. */
  @JsonProperty("delta_fp")
  private BigDecimal delta;

  /** {@code yes} or {@code no}. */
  @JsonProperty("side")
  private String side;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
