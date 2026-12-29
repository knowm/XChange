package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Response of {@code POST /order}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketPlaceOrderResponse {

  private final Boolean success;
  private final String errorMsg;
  private final String orderId;
  private final String status;

  @JsonCreator
  public PolymarketPlaceOrderResponse(
      @JsonProperty("success") Boolean success,
      @JsonProperty("errorMsg") String errorMsg,
      @JsonProperty("orderID") @JsonAlias({"order_id", "id"}) String orderId,
      @JsonProperty("status") String status) {
    this.success = success;
    this.errorMsg = errorMsg;
    this.orderId = orderId;
    this.status = status;
  }

  public Boolean getSuccess() {
    return success;
  }

  public String getErrorMsg() {
    return errorMsg;
  }

  public String getOrderId() {
    return orderId;
  }

  public String getStatus() {
    return status;
  }
}
