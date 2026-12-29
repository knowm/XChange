package org.knowm.xchange.kalshi.service;

import java.io.IOException;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.kalshi.dto.account.KalshiBalanceResponse;

public class KalshiAccountServiceRaw extends KalshiBaseService {

  protected KalshiAccountServiceRaw(KalshiExchange exchange) {
    super(exchange);
  }

  public KalshiBalanceResponse getKalshiBalance() throws IOException {
    checkAuthenticated();
    return kalshi.getBalance(apiKey, signatureCreator, timestamp());
  }
}
