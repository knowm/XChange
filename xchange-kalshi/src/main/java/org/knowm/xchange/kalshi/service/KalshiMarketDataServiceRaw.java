package org.knowm.xchange.kalshi.service;

import java.io.IOException;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiExchangeStatus;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarket;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarketsResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiOrderbook;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiTradesResponse;

public class KalshiMarketDataServiceRaw extends KalshiBaseService {

  protected KalshiMarketDataServiceRaw(KalshiExchange exchange) {
    super(exchange);
  }

  public KalshiExchangeStatus getKalshiExchangeStatus() throws IOException {
    return kalshi.getExchangeStatus();
  }

  public KalshiMarketsResponse getKalshiMarkets(
      Integer limit,
      String cursor,
      String eventTicker,
      String seriesTicker,
      String status,
      String tickers)
      throws IOException {
    return kalshi.getMarkets(limit, cursor, eventTicker, seriesTicker, status, tickers);
  }

  public KalshiMarket getKalshiMarket(String marketTicker) throws IOException {
    return kalshi.getMarket(marketTicker).getMarket();
  }

  public KalshiOrderbook getKalshiOrderbook(String marketTicker, Integer depth) throws IOException {
    return kalshi.getOrderbook(marketTicker, depth).getOrderbook();
  }

  public KalshiTradesResponse getKalshiTrades(String marketTicker, Integer limit, String cursor)
      throws IOException {
    return kalshi.getTrades(marketTicker, limit, cursor);
  }
}
