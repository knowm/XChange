package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiTrade {

  @JsonProperty("trade_id")
  private String tradeId;

  @JsonProperty("ticker")
  private String ticker;

  @JsonProperty("count_fp")
  private BigDecimal count;

  @JsonProperty("yes_price_dollars")
  private BigDecimal yesPrice;

  @JsonProperty("no_price_dollars")
  private BigDecimal noPrice;

  /** Side of the market the taker bought: {@code yes} or {@code no}. */
  @JsonProperty("taker_outcome_side")
  private String takerOutcomeSide;

  /** Book side of the taker order in YES terms: {@code bid} or {@code ask}. */
  @JsonProperty("taker_book_side")
  private String takerBookSide;

  @JsonProperty("created_time")
  private String createdTime;
}
