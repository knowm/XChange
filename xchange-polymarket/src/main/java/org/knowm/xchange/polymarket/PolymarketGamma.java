package org.knowm.xchange.polymarket;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import org.knowm.xchange.polymarket.dto.marketdata.PolymarketGammaEvent;

/**
 * Polymarket Gamma API ({@code https://gamma-api.polymarket.com}) — public market metadata, used to
 * resolve instruments to CLOB token ids.
 */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public interface PolymarketGamma {

  @GET
  @Path("events/slug/{slug}")
  PolymarketGammaEvent getEventBySlug(@PathParam("slug") String slug) throws IOException;
}
