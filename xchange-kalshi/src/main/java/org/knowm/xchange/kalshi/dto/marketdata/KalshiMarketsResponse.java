package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiMarketsResponse {

  @JsonProperty("markets")
  private List<KalshiMarket> markets;

  @JsonProperty("cursor")
  private String cursor;
}
