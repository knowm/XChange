package org.knowm.xchange.kalshi.service;

import java.io.IOException;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.kalshi.KalshiAdapters;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.service.marketdata.MarketDataService;

public class KalshiMarketDataService extends KalshiMarketDataServiceRaw
    implements MarketDataService {

  public KalshiMarketDataService(KalshiExchange exchange) {
    super(exchange);
  }

  @Override
  public Ticker getTicker(CurrencyPair currencyPair, Object... args) throws IOException {
    return getTicker((Instrument) currencyPair, args);
  }

  @Override
  public Ticker getTicker(Instrument instrument, Object... args) throws IOException {
    return KalshiAdapters.adaptTicker(
        getKalshiMarket(KalshiAdapters.adaptMarketTicker(instrument)), instrument);
  }

  @Override
  public OrderBook getOrderBook(CurrencyPair currencyPair, Object... args) throws IOException {
    return getOrderBook((Instrument) currencyPair, args);
  }

  @Override
  public OrderBook getOrderBook(Instrument instrument, Object... args) throws IOException {
    return KalshiAdapters.adaptOrderBook(
        getKalshiOrderbook(KalshiAdapters.adaptMarketTicker(instrument), null), instrument);
  }

  @Override
  public Trades getTrades(CurrencyPair currencyPair, Object... args) throws IOException {
    return getTrades((Instrument) currencyPair, args);
  }

  @Override
  public Trades getTrades(Instrument instrument, Object... args) throws IOException {
    return KalshiAdapters.adaptTrades(
        getKalshiTrades(KalshiAdapters.adaptMarketTicker(instrument), null, null).getTrades(),
        instrument);
  }
}
