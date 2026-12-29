package org.knowm.xchange.polymarket.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Order book snapshot returned by {@code GET /book?token_id=...}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketOrderBook {

  private final String market;
  private final String assetId;
  private final String timestamp;
  private final String hash;
  private final List<PolymarketPriceLevel> bids;
  private final List<PolymarketPriceLevel> asks;

  @JsonCreator
  public PolymarketOrderBook(
      @JsonProperty("market") String market,
      @JsonProperty("asset_id") String assetId,
      @JsonProperty("timestamp") String timestamp,
      @JsonProperty("hash") String hash,
      @JsonProperty("bids") List<PolymarketPriceLevel> bids,
      @JsonProperty("asks") List<PolymarketPriceLevel> asks) {
    this.market = market;
    this.assetId = assetId;
    this.timestamp = timestamp;
    this.hash = hash;
    this.bids = bids;
    this.asks = asks;
  }

  public String getMarket() {
    return market;
  }

  public String getAssetId() {
    return assetId;
  }

  /** Unix epoch milliseconds, as a decimal string. */
  public String getTimestamp() {
    return timestamp;
  }

  public String getHash() {
    return hash;
  }

  public List<PolymarketPriceLevel> getBids() {
    return bids;
  }

  public List<PolymarketPriceLevel> getAsks() {
    return asks;
  }
}
