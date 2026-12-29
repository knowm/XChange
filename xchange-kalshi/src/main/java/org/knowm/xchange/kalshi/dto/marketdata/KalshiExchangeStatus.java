package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiExchangeStatus {

  @JsonProperty("exchange_active")
  private Boolean exchangeActive;

  @JsonProperty("trading_active")
  private Boolean tradingActive;
}
