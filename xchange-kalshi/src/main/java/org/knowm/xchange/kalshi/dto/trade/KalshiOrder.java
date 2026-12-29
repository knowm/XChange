package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiOrder {

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("client_order_id")
  private String clientOrderId;

  @JsonProperty("ticker")
  private String ticker;

  /** {@code resting}, {@code canceled} or {@code executed}. */
  @JsonProperty("status")
  private String status;

  /** {@code limit} or {@code market}. */
  @JsonProperty("type")
  private String type;

  /** {@code yes} or {@code no}. */
  @JsonProperty("outcome_side")
  private String outcomeSide;

  /** Book side in YES terms: {@code bid} or {@code ask}. */
  @JsonProperty("book_side")
  private String bookSide;

  @JsonProperty("yes_price_dollars")
  private BigDecimal yesPrice;

  @JsonProperty("no_price_dollars")
  private BigDecimal noPrice;

  @JsonProperty("initial_count_fp")
  private BigDecimal initialCount;

  @JsonProperty("fill_count_fp")
  private BigDecimal fillCount;

  @JsonProperty("remaining_count_fp")
  private BigDecimal remainingCount;

  @JsonProperty("taker_fees_dollars")
  private BigDecimal takerFees;

  @JsonProperty("maker_fees_dollars")
  private BigDecimal makerFees;

  @JsonProperty("created_time")
  private String createdTime;

  @JsonProperty("last_update_time")
  private String lastUpdateTime;

  @JsonProperty("expiration_time")
  private String expirationTime;
}
