package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiTradesResponse {

  @JsonProperty("trades")
  private List<KalshiTrade> trades;

  @JsonProperty("cursor")
  private String cursor;
}
