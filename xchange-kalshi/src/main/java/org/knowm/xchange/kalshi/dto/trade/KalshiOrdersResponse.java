package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiOrdersResponse {

  @JsonProperty("orders")
  private List<KalshiOrder> orders;

  @JsonProperty("cursor")
  private String cursor;
}
