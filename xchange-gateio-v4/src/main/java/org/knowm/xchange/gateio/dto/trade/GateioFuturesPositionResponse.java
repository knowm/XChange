package org.knowm.xchange.gateio.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;
import org.knowm.xchange.gateio.config.converter.LongSecondsToInstantConverter;
import org.knowm.xchange.gateio.config.converter.StringToFutureContractConverter;
import org.knowm.xchange.instrument.Instrument;

/**
 * A single futures position as reported by {@code GET /futures/{settle}/positions}. In dual (hedge)
 * mode Gate.io reports the long and the short side as separate records distinguished by {@link
 * #mode} ({@code dual_long} / {@code dual_short}), so one contract can appear twice.
 */
@Data
@Builder
@Jacksonized
public class GateioFuturesPositionResponse {

  @JsonProperty("id")
  Long id;

  @JsonProperty("contract")
  @JsonDeserialize(converter = StringToFutureContractConverter.class)
  Instrument contract;

  /** Signed size in contracts; its sign is only meaningful in single mode. */
  @JsonProperty("size")
  BigDecimal size;

  @JsonProperty("mode")
  String mode;

  @JsonProperty("entry_price")
  BigDecimal entryPrice;

  @JsonProperty("liq_price")
  BigDecimal liqPrice;

  @JsonProperty("liquidation_price")
  BigDecimal liquidationPrice;

  @JsonProperty("unrealised_pnl")
  BigDecimal unrealisedPnl;

  @JsonProperty("pos_margin_mode")
  String posMarginMode;

  @JsonProperty("leverage")
  BigDecimal leverage;

  @JsonProperty("open_time")
  @JsonDeserialize(converter = LongSecondsToInstantConverter.class)
  Instant openTime;

  @JsonProperty("update_time")
  @JsonDeserialize(converter = LongSecondsToInstantConverter.class)
  Instant updateTime;
}
