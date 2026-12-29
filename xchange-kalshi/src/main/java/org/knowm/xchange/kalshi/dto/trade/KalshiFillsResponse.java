package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiFillsResponse {

  @JsonProperty("fills")
  private List<KalshiFill> fills;

  @JsonProperty("cursor")
  private String cursor;
}
