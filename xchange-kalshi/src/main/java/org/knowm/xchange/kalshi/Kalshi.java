package org.knowm.xchange.kalshi;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import org.knowm.xchange.kalshi.dto.KalshiException;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiExchangeStatus;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarketResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarketsResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiOrderbookResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiTradesResponse;

/** Public (unauthenticated) Kalshi trade API v2 endpoints. */
@Path("trade-api/v2")
@Produces(MediaType.APPLICATION_JSON)
public interface Kalshi {

  @GET
  @Path("exchange/status")
  KalshiExchangeStatus getExchangeStatus() throws IOException, KalshiException;

  @GET
  @Path("markets")
  KalshiMarketsResponse getMarkets(
      @QueryParam("limit") Integer limit,
      @QueryParam("cursor") String cursor,
      @QueryParam("event_ticker") String eventTicker,
      @QueryParam("series_ticker") String seriesTicker,
      @QueryParam("status") String status,
      @QueryParam("tickers") String tickers)
      throws IOException, KalshiException;

  @GET
  @Path("markets/{ticker}")
  KalshiMarketResponse getMarket(@PathParam("ticker") String ticker)
      throws IOException, KalshiException;

  @GET
  @Path("markets/{ticker}/orderbook")
  KalshiOrderbookResponse getOrderbook(
      @PathParam("ticker") String ticker, @QueryParam("depth") Integer depth)
      throws IOException, KalshiException;

  @GET
  @Path("markets/trades")
  KalshiTradesResponse getTrades(
      @QueryParam("ticker") String ticker,
      @QueryParam("limit") Integer limit,
      @QueryParam("cursor") String cursor)
      throws IOException, KalshiException;
}
