package org.knowm.xchange.polymarket.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Event returned by the Gamma API ({@code GET /events/slug/{slug}}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketGammaEvent {

  private final String slug;
  private final List<PolymarketGammaMarket> markets;

  @JsonCreator
  public PolymarketGammaEvent(
      @JsonProperty("slug") String slug,
      @JsonProperty("markets") List<PolymarketGammaMarket> markets) {
    this.slug = slug;
    this.markets = markets;
  }

  public String getSlug() {
    return slug;
  }

  public List<PolymarketGammaMarket> getMarkets() {
    return markets;
  }
}
