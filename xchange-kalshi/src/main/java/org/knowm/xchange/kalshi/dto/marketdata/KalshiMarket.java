package org.knowm.xchange.kalshi.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/** A single Kalshi market. Prices are YES prices in dollars; counts are contract quantities. */
@Data
@Builder
@Jacksonized
public class KalshiMarket {

  @JsonProperty("ticker")
  private String ticker;

  @JsonProperty("event_ticker")
  private String eventTicker;

  @JsonProperty("market_type")
  private String marketType;

  @JsonProperty("status")
  private String status;

  @JsonProperty("result")
  private String result;

  @JsonProperty("yes_bid_dollars")
  private BigDecimal yesBid;

  @JsonProperty("yes_ask_dollars")
  private BigDecimal yesAsk;

  @JsonProperty("no_bid_dollars")
  private BigDecimal noBid;

  @JsonProperty("no_ask_dollars")
  private BigDecimal noAsk;

  @JsonProperty("last_price_dollars")
  private BigDecimal lastPrice;

  @JsonProperty("previous_price_dollars")
  private BigDecimal previousPrice;

  @JsonProperty("yes_bid_size_fp")
  private BigDecimal yesBidSize;

  @JsonProperty("yes_ask_size_fp")
  private BigDecimal yesAskSize;

  @JsonProperty("volume_fp")
  private BigDecimal volume;

  @JsonProperty("volume_24h_fp")
  private BigDecimal volume24h;

  @JsonProperty("open_interest_fp")
  private BigDecimal openInterest;

  @JsonProperty("open_time")
  private String openTime;

  @JsonProperty("close_time")
  private String closeTime;
}
