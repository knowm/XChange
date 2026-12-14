package info.bitrich.xchangestream.gateio.dto.response.orderbook;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.gateio.config.converter.StringToCurrencyPairConverter;
import org.knowm.xchange.instrument.Instrument;

@Data
public class OrderBookV2Response {

  @JsonProperty("t")
  private Instant timestamp;

  @JsonProperty("full")
  private boolean full;

  @JsonProperty("s")
  private String streamName;

  @JsonProperty("U")
  private Long firstUpdateId;

  @JsonProperty("u")
  private Long lastUpdateId;

  @JsonProperty("asks")
  @JsonAlias("a")
  private List<PriceSizeEntry> asks = new ArrayList<>();

  @JsonProperty("bids")
  @JsonAlias("b")
  private List<PriceSizeEntry> bids = new ArrayList<>();

  @JsonProperty("contract")
  @JsonDeserialize(converter = StringToCurrencyPairConverter.class)
  Instrument contract;

  /**
   * The spot order book update stream carries no {@code contract} field, only the stream name in
   * the form {@code ob.<BASE>_<QUOTE>.<level>}, so the instrument is derived from it.
   *
   * @return the traded instrument, or null if it cannot be resolved
   */
  @JsonIgnore
  public Instrument getInstrument() {
    if (contract != null) {
      return contract;
    }
    if (streamName == null || !streamName.startsWith("ob.")) {
      return null;
    }
    String[] currencies = streamName.substring(3).split("\\.")[0].split("_");
    return currencies.length == 2 ? new CurrencyPair(currencies[0], currencies[1]) : null;
  }

  @Data
  @Builder
  @Jacksonized
  @JsonFormat(shape = JsonFormat.Shape.ARRAY)
  public static class PriceSizeEntry {

    BigDecimal price;

    BigDecimal size;
  }
}
