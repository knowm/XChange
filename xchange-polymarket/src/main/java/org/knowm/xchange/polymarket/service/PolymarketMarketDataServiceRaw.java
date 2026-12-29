package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketOrderBook;

public class PolymarketMarketDataServiceRaw extends PolymarketBaseService {

  protected PolymarketMarketDataServiceRaw(PolymarketExchange exchange) {
    super(exchange);
  }

  public PolymarketOrderBook getPolymarketOrderBook(String tokenId)
      throws PolymarketException, IOException {
    return polymarket.getOrderBook(tokenId);
  }
}
