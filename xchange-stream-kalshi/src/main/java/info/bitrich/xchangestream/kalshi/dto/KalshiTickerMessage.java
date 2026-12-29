package info.bitrich.xchangestream.kalshi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/** Payload of a {@code ticker} websocket message. */
@Data
@Builder
@Jacksonized
public class KalshiTickerMessage {

  @JsonProperty("market_ticker")
  private String marketTicker;

  @JsonProperty("price_dollars")
  private BigDecimal price;

  @JsonProperty("yes_bid_dollars")
  private BigDecimal yesBid;

  @JsonProperty("yes_ask_dollars")
  private BigDecimal yesAsk;

  @JsonProperty("yes_bid_size_fp")
  private BigDecimal yesBidSize;

  @JsonProperty("yes_ask_size_fp")
  private BigDecimal yesAskSize;

  @JsonProperty("volume_fp")
  private BigDecimal volume;

  @JsonProperty("open_interest_fp")
  private BigDecimal openInterest;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
