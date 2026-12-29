package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiOrderResponse {

  @JsonProperty("order")
  private KalshiOrder order;
}
