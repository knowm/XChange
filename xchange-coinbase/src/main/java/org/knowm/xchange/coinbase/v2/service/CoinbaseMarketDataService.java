package org.knowm.xchange.coinbase.v2.service;

import java.io.IOException;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.exceptions.NotAvailableFromExchangeException;
import org.knowm.xchange.service.marketdata.MarketDataService;

public class CoinbaseMarketDataService extends CoinbaseMarketDataServiceRaw
    implements MarketDataService {

  public CoinbaseMarketDataService(Exchange exchange) {

    super(exchange);
  }

  /**
   * Returns Coinbase retail bid and ask quotes retrieved in separate requests. The v2 spot rate is
   * indicative, so the ticker leaves the last trade price unset. The quotes supply no timestamp or
   * volume.
   */
  @Override
  public Ticker getTicker(CurrencyPair pair, final Object... args) throws IOException {

    return new Ticker.Builder()
        .instrument(pair)
        .bid(getCoinbaseSellPrice(pair.getBase(), pair.getCounter()).getAmount())
        .ask(getCoinbaseBuyPrice(pair.getBase(), pair.getCounter()).getAmount())
        .build();
  }

  @Override
  public OrderBook getOrderBook(CurrencyPair currencyPair, final Object... args) {

    throw new NotAvailableFromExchangeException();
  }

  @Override
  public Trades getTrades(CurrencyPair currencyPair, final Object... args) {

    throw new NotAvailableFromExchangeException();
  }
}
