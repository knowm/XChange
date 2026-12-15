package org.knowm.xchange.bybit.dto.marketdata.instruments;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Data;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Data
public abstract class BybitInstrumentInfo {

  @JsonProperty("symbol")
  String symbol;

  @JsonProperty("baseCoin")
  String baseCoin;

  @JsonProperty("quoteCoin")
  String quoteCoin;

  @JsonProperty("status")
  InstrumentStatus status;

  public enum InstrumentStatus {
    PRE_LAUNCH("PreLaunch"),
    PENDING_OPEN("PendingOpen"),
    TRADING("Trading"),
    SETTLING("Settling"),
    DELIVERING("Delivering"),
    CLOSED("Closed"),
    /** A status this library does not recognise; reported by the exchange but not understood. */
    UNKNOWN(null);

    private final String raw;

    InstrumentStatus(String raw) {
      this.raw = raw;
    }

    @JsonValue
    public String getRaw() {
      // UNKNOWN has no exchange value; serialize its name so a round trip does not turn it into
      // null, which would look like "the exchange reported nothing".
      return raw == null ? name() : raw;
    }

    /**
     * Parses the raw exchange value, keeping unknown values observable instead of failing the whole
     * metadata load: an unrecognised string becomes {@link #UNKNOWN}, while an absent status stays
     * null.
     */
    @JsonCreator
    public static InstrumentStatus fromRaw(String raw) {
      if (raw == null) {
        return null;
      }
      for (InstrumentStatus status : values()) {
        if (status != UNKNOWN && status.raw.equals(raw)) {
          return status;
        }
      }
      return UNKNOWN;
    }
  }
}
