package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiFill {

  @JsonProperty("fill_id")
  private String fillId;

  @JsonProperty("trade_id")
  private String tradeId;

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("ticker")
  private String ticker;

  /** {@code yes} or {@code no}. */
  @JsonProperty("outcome_side")
  private String outcomeSide;

  /** Book side in YES terms: {@code bid} or {@code ask}. */
  @JsonProperty("book_side")
  private String bookSide;

  @JsonProperty("count_fp")
  private BigDecimal count;

  @JsonProperty("yes_price_dollars")
  private BigDecimal yesPrice;

  @JsonProperty("no_price_dollars")
  private BigDecimal noPrice;

  @JsonProperty("is_taker")
  private Boolean isTaker;

  /** Fee paid for this fill, in dollars. */
  @JsonProperty("fee_cost")
  private BigDecimal feeCost;

  @JsonProperty("created_time")
  private String createdTime;
}
