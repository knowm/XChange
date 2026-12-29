package org.knowm.xchange.kalshi.dto.trade;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/** Request body for {@code POST /trade-api/v2/portfolio/events/orders}. */
@Data
@Builder
@Jacksonized
@JsonInclude(JsonInclude.Include.NON_NULL)
public class KalshiCreateOrderRequest {

  @JsonProperty("ticker")
  private String ticker;

  @JsonProperty("client_order_id")
  private String clientOrderId;

  /** Book side in YES terms: {@code bid} buys YES, {@code ask} sells YES. */
  @JsonProperty("side")
  private String side;

  /** Number of contracts as a fixed-point string, for example {@code "10.00"}. */
  @JsonProperty("count")
  private String count;

  /** YES price in dollars as a fixed-point string, for example {@code "0.5600"}. */
  @JsonProperty("price")
  private String price;

  /** {@code good_till_canceled}, {@code immediate_or_cancel} or {@code fill_or_kill}. */
  @JsonProperty("time_in_force")
  private String timeInForce;

  @JsonProperty("post_only")
  private Boolean postOnly;

  /** {@code taker_at_cross} or {@code maker}. */
  @JsonProperty("self_trade_prevention_type")
  private String selfTradePreventionType;

  /** Optional expiration as a unix timestamp in seconds. */
  @JsonProperty("expiration_time")
  private Long expirationTime;
}
