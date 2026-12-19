package info.bitrich.xchangestream.gateio.dto.response.position;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;
import org.knowm.xchange.gateio.config.converter.LongSecondsToInstantConverter;
import org.knowm.xchange.gateio.config.converter.LongToInstantConverter;
import org.knowm.xchange.gateio.config.converter.StringToFutureContractConverter;
import org.knowm.xchange.instrument.Instrument;

/**
 * One entry of a {@code futures.positions} update. This is the WebSocket shape of a futures
 * position, which differs from the REST one (numeric prices, no {@code unrealised_pnl} or open
 * time), hence a dedicated payload instead of reusing the REST response DTO. In dual (hedge) mode
 * the long and the short side of a contract arrive as separate entries distinguished by {@link
 * #mode}.
 */
@Data
@Builder
@Jacksonized
public class FuturesPositionPayload {

  @JsonProperty("contract")
  @JsonDeserialize(converter = StringToFutureContractConverter.class)
  private Instrument contract;

  /** Size in contracts; a JSON string (possibly decimal) or a number, depending on the session. */
  @JsonProperty("size")
  private BigDecimal size;

  @JsonProperty("mode")
  private String mode;

  @JsonProperty("entry_price")
  private BigDecimal entryPrice;

  @JsonProperty("liq_price")
  private BigDecimal liqPrice;

  @JsonProperty("leverage")
  private BigDecimal leverage;

  @JsonProperty("pos_margin_mode")
  private String posMarginMode;

  @JsonProperty("time")
  @JsonDeserialize(converter = LongSecondsToInstantConverter.class)
  private Instant time;

  @JsonProperty("time_ms")
  @JsonDeserialize(converter = LongToInstantConverter.class)
  private Instant timeMs;

  @JsonProperty("update_id")
  private Long updateId;
}
