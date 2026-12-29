package org.knowm.xchange.polymarket;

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
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.account.PolymarketBalanceAllowance;
import org.knowm.xchange.polymarket.dto.trade.PolymarketCancelOrderRequest;
import org.knowm.xchange.polymarket.dto.trade.PolymarketCancelOrderResponse;
import org.knowm.xchange.polymarket.dto.trade.PolymarketClobOrder;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderRequest;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderResponse;
import si.mazi.rescu.ParamsDigest;

/**
 * Private (L2 header authenticated) endpoints of the Polymarket CLOB API.
 *
 * <p>Every call carries the five {@code POLY_*} headers: the funder/EOA address, the API key id,
 * the API passphrase, a Unix epoch seconds timestamp, and an HMAC-SHA256 signature of {@code
 * timestamp + method + path(+query) + body} computed by {@link
 * org.knowm.xchange.polymarket.service.PolymarketDigest}.
 */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public interface PolymarketAuthenticated {

  @POST
  @Path("order")
  @Consumes(MediaType.APPLICATION_JSON)
  PolymarketPlaceOrderResponse placeOrder(
      @HeaderParam("POLY_ADDRESS") String address,
      @HeaderParam("POLY_API_KEY") String apiKey,
      @HeaderParam("POLY_PASSPHRASE") String passphrase,
      @HeaderParam("POLY_TIMESTAMP") String timestamp,
      @HeaderParam("POLY_SIGNATURE") ParamsDigest signature,
      PolymarketPlaceOrderRequest order)
      throws PolymarketException, IOException;

  @DELETE
  @Path("order")
  @Consumes(MediaType.APPLICATION_JSON)
  PolymarketCancelOrderResponse cancelOrder(
      @HeaderParam("POLY_ADDRESS") String address,
      @HeaderParam("POLY_API_KEY") String apiKey,
      @HeaderParam("POLY_PASSPHRASE") String passphrase,
      @HeaderParam("POLY_TIMESTAMP") String timestamp,
      @HeaderParam("POLY_SIGNATURE") ParamsDigest signature,
      PolymarketCancelOrderRequest cancelRequest)
      throws PolymarketException, IOException;

  @GET
  @Path("data/order/{orderId}")
  PolymarketClobOrder getOrder(
      @HeaderParam("POLY_ADDRESS") String address,
      @HeaderParam("POLY_API_KEY") String apiKey,
      @HeaderParam("POLY_PASSPHRASE") String passphrase,
      @HeaderParam("POLY_TIMESTAMP") String timestamp,
      @HeaderParam("POLY_SIGNATURE") ParamsDigest signature,
      @PathParam("orderId") String orderId)
      throws PolymarketException, IOException;

  @GET
  @Path("balance-allowance")
  PolymarketBalanceAllowance getBalanceAllowance(
      @HeaderParam("POLY_ADDRESS") String address,
      @HeaderParam("POLY_API_KEY") String apiKey,
      @HeaderParam("POLY_PASSPHRASE") String passphrase,
      @HeaderParam("POLY_TIMESTAMP") String timestamp,
      @HeaderParam("POLY_SIGNATURE") ParamsDigest signature,
      @QueryParam("asset_type") String assetType,
      @QueryParam("signature_type") Integer signatureType)
      throws PolymarketException, IOException;
}
