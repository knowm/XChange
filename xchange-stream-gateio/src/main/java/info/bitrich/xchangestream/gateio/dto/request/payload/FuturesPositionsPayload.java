package info.bitrich.xchangestream.gateio.dto.request.payload;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;
import org.knowm.xchange.gateio.GateioAdapters;
import org.knowm.xchange.instrument.Instrument;

/**
 * Subscription payload for {@code futures.positions}: {@code [userId, contract]}. The user id is a
 * deprecated placeholder that Gate.io still requires in the first slot; {@code !all} subscribes to
 * the positions of every contract.
 */
@Data
@Builder
@Jacksonized
public class FuturesPositionsPayload {

  /** Deprecated Gate.io placeholder, kept only to satisfy the subscription format. */
  private static final String USER_ID_PLACEHOLDER = "20011";

  private Instrument instrument;

  @JsonValue
  public String[] toPayload() {
    String contract = instrument == null ? "!all" : GateioAdapters.toGateioInstrument(instrument);
    return new String[] {USER_ID_PLACEHOLDER, contract};
  }
}
