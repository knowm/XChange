package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.polymarket.PolymarketAdapters;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.service.marketdata.MarketDataService;

public class PolymarketMarketDataService extends PolymarketMarketDataServiceRaw
    implements MarketDataService {

  public PolymarketMarketDataService(PolymarketExchange exchange) {
    super(exchange);
  }

  @Override
  public OrderBook getOrderBook(CurrencyPair currencyPair, Object... args) throws IOException {
    return getOrderBook((Instrument) currencyPair, args);
  }

  /**
   * Returns the order book of one outcome token. The CLOB token id is taken from {@code args[0]}
   * when given, otherwise resolved from the instrument via {@link
   * PolymarketExchange#getTokenId(Instrument)}.
   */
  @Override
  public OrderBook getOrderBook(Instrument instrument, Object... args) throws IOException {
    String tokenId =
        args != null && args.length > 0 && args[0] instanceof String
            ? (String) args[0]
            : exchange.getTokenId(instrument);
    return PolymarketAdapters.adaptOrderBook(getPolymarketOrderBook(tokenId), instrument);
  }
}
