package info.bitrich.xchangestream.gateio.dto.request.userTradePayload;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.jackson.Jacksonized;

/**
 * The {@code req_param} payload of the {@code spot.order_amend} WebSocket channel, mirroring the
 * {@code OrderPatch} body of {@code PATCH /spot/orders/{order_id}}.
 *
 * <p>{@code amount} is the new total quantity of the order, not the unfilled part and not a delta.
 * A value below the already filled quantity makes Gate.io cancel the order. Only {@code price} or
 * {@code amount} may be set, but at least one of them is required.
 */
@Data
@Builder
@Jacksonized
@NoArgsConstructor
@AllArgsConstructor
public class GateioWsAmendOrderSpot {

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("currency_pair")
  private String currencyPair;

  @JsonProperty("price")
  private String price;

  @JsonProperty("amount")
  private String amount;
}
