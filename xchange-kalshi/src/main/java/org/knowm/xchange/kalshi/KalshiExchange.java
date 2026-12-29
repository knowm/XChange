package org.knowm.xchange.kalshi;

import org.knowm.xchange.BaseExchange;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.kalshi.service.KalshiAccountService;
import org.knowm.xchange.kalshi.service.KalshiClockSync;
import org.knowm.xchange.kalshi.service.KalshiMarketDataService;
import org.knowm.xchange.kalshi.service.KalshiTradeService;

/**
 * Exchange adapter for <a href="https://kalshi.com">Kalshi</a>, a CFTC-regulated prediction market.
 *
 * <p>Kalshi lists binary event contracts that settle at $1 if the event resolves YES and $0
 * otherwise, with prices quoted in USD between $0 and $1. Markets are identified by their Kalshi
 * market ticker (for example {@code KXHIGHNY-24DEC31-T60}); this adapter represents each market as
 * a {@link org.knowm.xchange.currency.CurrencyPair} whose base currency code is the market ticker
 * and whose counter currency is {@code USD}. All prices exposed through the XChange interfaces are
 * YES prices in dollars: bids are resting YES buy orders and asks are derived from resting NO buy
 * orders at {@code 1 - noPrice}.
 *
 * <p>Private endpoints are authenticated with RSA-PSS (SHA-256) request signing as described in the
 * <a href="https://docs.kalshi.com/getting_started/api_keys">Kalshi API documentation</a>. The
 * {@link ExchangeSpecification#setApiKey(String) apiKey} is the Kalshi API key id and the {@link
 * ExchangeSpecification#setSecretKey(String) secretKey} is the RSA private key in PEM (PKCS#1 or
 * PKCS#8) or plain base64 DER form. Signing timestamps are calibrated against Kalshi's server clock
 * via {@link KalshiClockSync}, so trading works from hosts whose local clock drifts beyond Kalshi's
 * 30 second tolerance. Websocket market data streaming is available through the companion {@code
 * xchange-stream-kalshi} module.
 */
public class KalshiExchange extends BaseExchange implements Exchange {

  private KalshiClockSync clockSync;

  @Override
  protected void initServices() {
    this.clockSync = new KalshiClockSync(exchangeSpecification.getSslUri());
    this.marketDataService = new KalshiMarketDataService(this);
    this.accountService = new KalshiAccountService(this);
    this.tradeService = new KalshiTradeService(this);
  }

  @Override
  public ExchangeSpecification getDefaultExchangeSpecification() {
    ExchangeSpecification exchangeSpecification = new ExchangeSpecification(this.getClass());
    exchangeSpecification.setSslUri("https://api.elections.kalshi.com");
    exchangeSpecification.setHost("api.elections.kalshi.com");
    exchangeSpecification.setPort(443);
    exchangeSpecification.setExchangeName("Kalshi");
    exchangeSpecification.setExchangeDescription(
        "Kalshi is a regulated prediction market for trading binary event contracts.");
    return exchangeSpecification;
  }

  /** Clock synchronization used to calibrate signing timestamps against Kalshi's server time. */
  public KalshiClockSync getClockSync() {
    return clockSync;
  }
}
