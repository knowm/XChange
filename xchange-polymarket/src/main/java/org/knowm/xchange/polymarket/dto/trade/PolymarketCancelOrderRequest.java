package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Body of {@code DELETE /order}: {@code {"orderID": "..."}}. */
public class PolymarketCancelOrderRequest {

  private final String orderId;

  public PolymarketCancelOrderRequest(String orderId) {
    this.orderId = orderId;
  }

  @JsonProperty("orderID")
  public String getOrderId() {
    return orderId;
  }
}
