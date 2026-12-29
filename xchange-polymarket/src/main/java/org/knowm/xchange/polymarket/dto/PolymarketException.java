package org.knowm.xchange.polymarket.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import si.mazi.rescu.HttpStatusExceptionSupport;

/** Error envelope returned by the Polymarket CLOB API: {@code {"error": "..."}}. */
public class PolymarketException extends HttpStatusExceptionSupport {

  public PolymarketException(@JsonProperty("error") String error) {
    super(error);
  }
}
