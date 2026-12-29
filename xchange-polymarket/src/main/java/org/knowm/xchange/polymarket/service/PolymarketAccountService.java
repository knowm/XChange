package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.dto.account.AccountInfo;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.account.Wallet;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.dto.account.PolymarketBalanceAllowance;
import org.knowm.xchange.service.account.AccountService;

public class PolymarketAccountService extends PolymarketAccountServiceRaw
    implements AccountService {

  /** USDC (and Polymarket outcome tokens) use 6 decimals on Polygon. */
  private static final int USDC_DECIMALS = 6;

  public PolymarketAccountService(PolymarketExchange exchange) {
    super(exchange);
  }

  /** Returns the USDC collateral balance available to the configured signature type. */
  @Override
  public AccountInfo getAccountInfo() throws IOException {
    String address = address();
    PolymarketBalanceAllowance balanceAllowance =
        getPolymarketBalanceAllowance("COLLATERAL", signatureType().getValue());
    BigDecimal balance =
        balanceAllowance.getBalance() == null
            ? BigDecimal.ZERO
            : balanceAllowance.getBalance().movePointLeft(USDC_DECIMALS);
    Balance usdc = new Balance(Currency.USDC, balance, balance);
    return new AccountInfo(
        address, Wallet.Builder.from(Collections.singletonList(usdc)).id(address).build());
  }
}
