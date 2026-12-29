package org.knowm.xchange.kalshi;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import org.knowm.xchange.kalshi.dto.KalshiException;
import org.knowm.xchange.kalshi.dto.account.KalshiBalanceResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiCancelOrderResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderRequest;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiFillsResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrderResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrdersResponse;
import si.mazi.rescu.ParamsDigest;

/**
 * Private Kalshi trade API v2 endpoints, authenticated with an API key id and an RSA-PSS signature
 * over {@code timestamp + method + path}.
 */
@Path("trade-api/v2")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface KalshiAuthenticated extends Kalshi {

  String ACCESS_KEY = "KALSHI-ACCESS-KEY";
  String ACCESS_SIGNATURE = "KALSHI-ACCESS-SIGNATURE";
  String ACCESS_TIMESTAMP = "KALSHI-ACCESS-TIMESTAMP";

  @GET
  @Path("portfolio/balance")
  KalshiBalanceResponse getBalance(
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;

  @POST
  @Path("portfolio/events/orders")
  KalshiCreateOrderResponse createOrder(
      KalshiCreateOrderRequest request,
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;

  @DELETE
  @Path("portfolio/events/orders/{order_id}")
  KalshiCancelOrderResponse cancelOrder(
      @PathParam("order_id") String orderId,
      @QueryParam("market_ticker") String marketTicker,
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;

  @GET
  @Path("portfolio/orders/{order_id}")
  KalshiOrderResponse getOrder(
      @PathParam("order_id") String orderId,
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;

  @GET
  @Path("portfolio/orders")
  KalshiOrdersResponse getOrders(
      @QueryParam("ticker") String ticker,
      @QueryParam("status") String status,
      @QueryParam("limit") Integer limit,
      @QueryParam("cursor") String cursor,
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;

  @GET
  @Path("portfolio/fills")
  KalshiFillsResponse getFills(
      @QueryParam("ticker") String ticker,
      @QueryParam("order_id") String orderId,
      @QueryParam("limit") Integer limit,
      @QueryParam("cursor") String cursor,
      @HeaderParam(ACCESS_KEY) String apiKey,
      @HeaderParam(ACCESS_SIGNATURE) ParamsDigest signature,
      @HeaderParam(ACCESS_TIMESTAMP) String timestamp)
      throws IOException, KalshiException;
}
