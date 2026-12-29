package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.account.PolymarketBalanceAllowance;

public class PolymarketAccountServiceRaw extends PolymarketBaseService {

  protected PolymarketAccountServiceRaw(PolymarketExchange exchange) {
    super(exchange);
  }

  /**
   * Fetches the balance and allowance of the given asset type ({@code COLLATERAL} for USDC, or
   * {@code CONDITIONAL} for an outcome token).
   */
  public PolymarketBalanceAllowance getPolymarketBalanceAllowance(
      String assetType, int signatureType) throws PolymarketException, IOException {
    return polymarketAuthenticated.getBalanceAllowance(
        address(),
        apiKey(),
        passphrase(),
        timestamp(),
        signatureCreator(),
        assetType,
        signatureType);
  }
}
