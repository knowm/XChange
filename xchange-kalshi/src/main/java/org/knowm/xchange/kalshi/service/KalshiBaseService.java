package org.knowm.xchange.kalshi.service;

import org.knowm.xchange.client.ExchangeRestProxyBuilder;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.kalshi.KalshiAuthenticated;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.service.BaseExchangeService;
import org.knowm.xchange.service.BaseService;

public class KalshiBaseService extends BaseExchangeService implements BaseService {

  protected final KalshiAuthenticated kalshi;
  protected final String apiKey;
  protected final KalshiDigest signatureCreator;
  protected final KalshiClockSync clockSync;

  protected KalshiBaseService(KalshiExchange exchange) {
    super(exchange);
    this.kalshi =
        ExchangeRestProxyBuilder.forInterface(
                KalshiAuthenticated.class, exchange.getExchangeSpecification())
            .build();
    this.apiKey = exchange.getExchangeSpecification().getApiKey();
    this.signatureCreator =
        KalshiDigest.createInstance(exchange.getExchangeSpecification().getSecretKey());
    this.clockSync = exchange.getClockSync();
  }

  /** Signing timestamp in milliseconds, calibrated against Kalshi's server clock. */
  protected String timestamp() {
    return String.valueOf(clockSync.currentTimeMillis());
  }

  protected void checkAuthenticated() {
    if (apiKey == null || signatureCreator == null) {
      throw new ExchangeSecurityException(
          "Kalshi private endpoints require an apiKey (API key id) and secretKey (RSA private"
              + " key)");
    }
  }
}
