package org.knowm.xchange.polymarket.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** One price level of a Polymarket CLOB order book: price in USDC, size in outcome tokens. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PolymarketPriceLevel {

  private final BigDecimal price;
  private final BigDecimal size;

  @JsonCreator
  public PolymarketPriceLevel(
      @JsonProperty("price") BigDecimal price, @JsonProperty("size") BigDecimal size) {
    this.price = price;
    this.size = size;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public BigDecimal getSize() {
    return size;
  }
}
