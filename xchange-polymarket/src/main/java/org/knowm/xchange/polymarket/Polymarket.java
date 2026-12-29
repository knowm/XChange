package org.knowm.xchange.polymarket;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketOrderBook;

/** Public endpoints of the Polymarket CLOB API ({@code https://clob.polymarket.com}). */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public interface Polymarket {

  @GET
  @Path("book")
  PolymarketOrderBook getOrderBook(@QueryParam("token_id") String tokenId)
      throws PolymarketException, IOException;
}
