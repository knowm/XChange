package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Body of {@code POST /order}: the signed order, the API key of the credentials owner, and the
 * order's time in force.
 */
public class PolymarketPlaceOrderRequest {

  private final PolymarketOrderPayload order;
  private final String owner;
  private final String orderType;
  private final boolean postOnly;

  public PolymarketPlaceOrderRequest(
      PolymarketOrderPayload order, String owner, String orderType, boolean postOnly) {
    this.order = order;
    this.owner = owner;
    this.orderType = orderType;
    this.postOnly = postOnly;
  }

  @JsonProperty("order")
  public PolymarketOrderPayload getOrder() {
    return order;
  }

  /** The API key (credentials id), not an address. */
  @JsonProperty("owner")
  public String getOwner() {
    return owner;
  }

  /** {@code GTC}, {@code GTD}, {@code FOK} or {@code FAK}. */
  @JsonProperty("orderType")
  public String getOrderType() {
    return orderType;
  }

  @JsonProperty("postOnly")
  public boolean isPostOnly() {
    return postOnly;
  }
}
