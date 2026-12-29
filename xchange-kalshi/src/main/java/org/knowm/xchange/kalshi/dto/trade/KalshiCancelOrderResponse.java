package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiCancelOrderResponse {

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("client_order_id")
  private String clientOrderId;

  /** Number of contracts removed from the book by the cancellation. */
  @JsonProperty("reduced_by")
  private BigDecimal reducedBy;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
