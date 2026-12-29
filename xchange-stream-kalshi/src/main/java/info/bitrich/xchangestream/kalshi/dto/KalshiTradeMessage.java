package info.bitrich.xchangestream.kalshi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/** Payload of a {@code trade} websocket message. */
@Data
@Builder
@Jacksonized
public class KalshiTradeMessage {

  @JsonProperty("trade_id")
  private String tradeId;

  @JsonProperty("market_ticker")
  private String marketTicker;

  @JsonProperty("yes_price_dollars")
  private BigDecimal yesPrice;

  @JsonProperty("no_price_dollars")
  private BigDecimal noPrice;

  @JsonProperty("count_fp")
  private BigDecimal count;

  /** {@code yes} or {@code no}. */
  @JsonProperty("taker_outcome_side")
  private String takerOutcomeSide;

  /** Book side of the taker order in YES terms: {@code bid} or {@code ask}. */
  @JsonProperty("taker_book_side")
  private String takerBookSide;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
