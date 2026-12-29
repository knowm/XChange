package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiCreateOrderResponse {

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("client_order_id")
  private String clientOrderId;

  @JsonProperty("fill_count")
  private BigDecimal fillCount;

  @JsonProperty("remaining_count")
  private BigDecimal remainingCount;

  @JsonProperty("average_fill_price")
  private BigDecimal averageFillPrice;

  @JsonProperty("average_fee_paid")
  private BigDecimal averageFeePaid;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
