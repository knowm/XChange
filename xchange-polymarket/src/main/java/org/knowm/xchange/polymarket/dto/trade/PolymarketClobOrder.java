package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** An order as returned by the data API ({@code GET /data/order/{id}}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketClobOrder {

  private final String id;
  private final String status;
  private final String side;
  private final String assetId;
  private final String market;
  private final BigDecimal price;
  private final BigDecimal originalSize;
  private final BigDecimal sizeMatched;
  private final Long createdAt;

  @JsonCreator
  public PolymarketClobOrder(
      @JsonProperty("id") String id,
      @JsonProperty("status") String status,
      @JsonProperty("side") String side,
      @JsonProperty("asset_id") String assetId,
      @JsonProperty("market") String market,
      @JsonProperty("price") BigDecimal price,
      @JsonProperty("original_size") BigDecimal originalSize,
      @JsonProperty("size_matched") BigDecimal sizeMatched,
      @JsonProperty("created_at") Long createdAt) {
    this.id = id;
    this.status = status;
    this.side = side;
    this.assetId = assetId;
    this.market = market;
    this.price = price;
    this.originalSize = originalSize;
    this.sizeMatched = sizeMatched;
    this.createdAt = createdAt;
  }

  public String getId() {
    return id;
  }

  /** {@code LIVE}, {@code MATCHED}, {@code DELAYED}, {@code UNMATCHED} or {@code CANCELED}. */
  public String getStatus() {
    return status;
  }

  public String getSide() {
    return side;
  }

  /** The CLOB token id of the outcome token this order trades. */
  public String getAssetId() {
    return assetId;
  }

  /** The condition id of the market. */
  public String getMarket() {
    return market;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public BigDecimal getOriginalSize() {
    return originalSize;
  }

  public BigDecimal getSizeMatched() {
    return sizeMatched;
  }

  /** Unix epoch seconds. */
  public Long getCreatedAt() {
    return createdAt;
  }
}
