package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Response of {@code DELETE /order}: the ids that were canceled and, for the rest, the reason they
 * were not.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketCancelOrderResponse {

  private final List<String> canceled;
  private final Map<String, String> notCanceled;

  @JsonCreator
  public PolymarketCancelOrderResponse(
      @JsonProperty("canceled") List<String> canceled,
      @JsonProperty("not_canceled") Map<String, String> notCanceled) {
    this.canceled = canceled;
    this.notCanceled = notCanceled;
  }

  public List<String> getCanceled() {
    return canceled;
  }

  public Map<String, String> getNotCanceled() {
    return notCanceled;
  }
}
