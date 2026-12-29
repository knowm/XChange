package org.knowm.xchange.kalshi.dto.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

@Data
@Builder
@Jacksonized
public class KalshiBalanceResponse {

  /** Available balance in cents. */
  @JsonProperty("balance")
  private Long balanceCents;

  /** Available balance in dollars. */
  @JsonProperty("balance_dollars")
  private BigDecimal balanceDollars;

  @JsonProperty("updated_ts")
  private Long updatedTs;
}
