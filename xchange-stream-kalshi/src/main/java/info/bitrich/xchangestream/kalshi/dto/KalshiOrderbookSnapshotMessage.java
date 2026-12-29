package info.bitrich.xchangestream.kalshi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;

/**
 * Payload of an {@code orderbook_snapshot} websocket message. Levels are {@code [price, count]}
 * pairs with dollar prices, sorted ascending by price; a side is omitted when it is empty.
 */
@Data
@Builder
@Jacksonized
public class KalshiOrderbookSnapshotMessage {

  @JsonProperty("market_ticker")
  private String marketTicker;

  @JsonProperty("yes_dollars_fp")
  private List<List<BigDecimal>> yesBids;

  @JsonProperty("no_dollars_fp")
  private List<List<BigDecimal>> noBids;

  @JsonProperty("ts_ms")
  private Long tsMs;
}
