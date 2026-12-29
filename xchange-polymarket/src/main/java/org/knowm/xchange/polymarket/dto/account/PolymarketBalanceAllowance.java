package org.knowm.xchange.polymarket.dto.account;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Response of {@code GET /balance-allowance}. Values are raw token base units: USDC and Polymarket
 * outcome tokens both use 6 decimals, so {@code "1000000"} is 1 USDC.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketBalanceAllowance {

  private final BigDecimal balance;
  private final BigDecimal allowance;

  @JsonCreator
  public PolymarketBalanceAllowance(
      @JsonProperty("balance") BigDecimal balance,
      @JsonProperty("allowance") BigDecimal allowance) {
    this.balance = balance;
    this.allowance = allowance;
  }

  /** Balance in 6-decimal base units. */
  public BigDecimal getBalance() {
    return balance;
  }

  /** Allowance in 6-decimal base units; may be absent. */
  public BigDecimal getAllowance() {
    return allowance;
  }
}
