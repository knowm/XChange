package org.knowm.xchange.gateio.dto.marketdata;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;
import lombok.Data;
import lombok.extern.jackson.Jacksonized;
import org.knowm.xchange.gateio.config.converter.DoubleSecondsToInstantConverter;

@Data
@Builder
@Jacksonized
public class GateioCurrencyPairDetails {

  @JsonProperty("id")
  String id;

  @JsonProperty("base")
  String asset;

  @JsonProperty("quote")
  String quote;

  @JsonProperty("fee")
  BigDecimal fee;

  @JsonProperty("min_base_amount")
  BigDecimal minAssetAmount;

  @JsonProperty("min_quote_amount")
  BigDecimal minQuoteAmount;

  @JsonProperty("max_base_amount")
  BigDecimal maxAssetAmount;

  @JsonProperty("max_quote_amount")
  BigDecimal maxQuoteAmount;

  @JsonProperty("amount_precision")
  Integer assetScale;

  @JsonProperty("precision")
  Integer quoteScale;

  @JsonProperty("trade_status")
  String tradeStatus;

  @JsonProperty("sell_start")
  @JsonDeserialize(converter = DoubleSecondsToInstantConverter.class)
  Instant startOfSells;

  @JsonProperty("buy_start")
  @JsonDeserialize(converter = DoubleSecondsToInstantConverter.class)
  Instant startOfBuys;

  @JsonProperty("delisting_time")
  @JsonDeserialize(converter = DoubleSecondsToInstantConverter.class)
  Instant delistingTime;

  @JsonProperty("type")
  String type;

  @JsonProperty("st_tag")
  Boolean stTag;
}
