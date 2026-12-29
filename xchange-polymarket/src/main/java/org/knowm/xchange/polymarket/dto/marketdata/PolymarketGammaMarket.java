package org.knowm.xchange.polymarket.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** One market of a Gamma API event. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketGammaMarket {

  private final String question;
  private final String clobTokenIds;

  @JsonCreator
  public PolymarketGammaMarket(
      @JsonProperty("question") String question,
      @JsonProperty("clobTokenIds") String clobTokenIds) {
    this.question = question;
    this.clobTokenIds = clobTokenIds;
  }

  public String getQuestion() {
    return question;
  }

  /**
   * The CLOB token ids of the market's outcome tokens, as a JSON-encoded string array (the Gamma
   * API nests a JSON string inside the JSON response), e.g. {@code "[\"123...\", \"456...\"]"} with
   * the first entry being the YES outcome.
   */
  public String getClobTokenIds() {
    return clobTokenIds;
  }
}
