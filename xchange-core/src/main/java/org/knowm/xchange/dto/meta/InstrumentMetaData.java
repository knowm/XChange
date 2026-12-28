package org.knowm.xchange.dto.meta;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import lombok.Builder;
import lombok.Data;
import org.knowm.xchange.currency.Currency;

@Data
public class InstrumentMetaData implements Serializable {

  /** Trading fee (fraction) */
  private final BigDecimal tradingFee;

  /** Trading fee tiers by volume (fraction). Sorted in ascending order by quantity */
  private final FeeTier[] feeTiers;

  /** Minimum trade amount */
  private final BigDecimal minimumAmount;

  /** Maximum trade amount */
  private final BigDecimal maximumAmount;

  /** Minimum trade amount */
  private final BigDecimal counterMinimumAmount;

  /** Maximum trade amount */
  private final BigDecimal counterMaximumAmount;

  /** Decimal places for counter amount */
  private final Integer priceScale;

  /** Decimal places for volume amount */
  private final Integer volumeScale;

  /** Amount step size. If set, any amounts must be a multiple of this */
  private final BigDecimal amountStepSize;

  /** Price step size. If set, any price must be a multiple of this */
  private final BigDecimal priceStepSize;

  /** Currency that will be used to change for this trade. */
  private final Currency tradingFeeCurrency;

  /** Is market order type allowed on this pair. */
  private final boolean marketOrderEnabled;

  private final BigDecimal contractValue;

  /** Normalised trading status of this instrument. Null when the exchange does not report one. */
  private final InstrumentStatus status;

  /** Date the instrument was listed. */
  private final Instant listingDate;

  /** Date the instrument was (or will be) delisted. */
  private final Instant delistingDate;

  /** Date the instrument (e.g. a futures contract) expires. */
  private final Instant expirationDate;

  /** Asset class of this instrument. Null when the exchange does not report one. */
  private final InstrumentAssetClass assetClass;

  /** Underlying symbol, e.g. AAPL, TSLA, SPY. Null when the exchange does not report one. */
  private final String underlyingSymbol;

  /**
   * Market region used to select a trading calendar. Null when the exchange does not report one or
   * the region is not applicable.
   */
  private final MarketRegion marketRegion;

  /**
   * Multiplier for tokenized spot securities. Null when the exchange does not report one. This is
   * not the derivative contract value.
   */
  private final BigDecimal tokenMultiplier;

  @Builder
  @JsonCreator
  public InstrumentMetaData(
      @JsonProperty("trading_fee") BigDecimal tradingFee,
      @JsonProperty("fee_tiers") FeeTier[] feeTiers,
      @JsonProperty("min_amount") BigDecimal minimumAmount,
      @JsonProperty("max_amount") BigDecimal maximumAmount,
      @JsonProperty("counter_min_amount") BigDecimal counterMinimumAmount,
      @JsonProperty("counter_max_amount") BigDecimal counterMaximumAmount,
      @JsonProperty("price_scale") Integer priceScale,
      @JsonProperty("volume_scale") Integer volumeScale,
      @JsonProperty("amount_step_size") BigDecimal amountStepSize,
      @JsonProperty("price_step_size") BigDecimal priceStepSize,
      @JsonProperty("trading_fee_currency") Currency tradingFeeCurrency,
      @JsonProperty("market_order_enabled") boolean marketOrderEnabled,
      @JsonProperty("contract_value") BigDecimal contractValue,
      @JsonProperty("status") InstrumentStatus status,
      @JsonProperty("listing_date") Instant listingDate,
      @JsonProperty("delisting_date") Instant delistingDate,
      @JsonProperty("expiration_date") Instant expirationDate,
      @JsonProperty("asset_class") InstrumentAssetClass assetClass,
      @JsonProperty("underlying_symbol") String underlyingSymbol,
      @JsonProperty("market_region") MarketRegion marketRegion,
      @JsonProperty("token_multiplier") BigDecimal tokenMultiplier) {
    this.tradingFee = tradingFee;
    if (feeTiers != null) {
      Arrays.sort(feeTiers);
    }
    this.feeTiers = feeTiers;
    this.minimumAmount = (minimumAmount != null) ? minimumAmount.stripTrailingZeros() : null;
    this.maximumAmount = (maximumAmount != null) ? maximumAmount.stripTrailingZeros() : null;
    this.counterMinimumAmount =
        (counterMinimumAmount != null) ? counterMinimumAmount.stripTrailingZeros() : null;
    this.counterMaximumAmount =
        (counterMaximumAmount != null) ? counterMaximumAmount.stripTrailingZeros() : null;
    this.priceScale = priceScale;
    this.volumeScale = volumeScale;
    this.amountStepSize = (amountStepSize != null) ? amountStepSize.stripTrailingZeros() : null;
    this.priceStepSize = (priceStepSize != null) ? priceStepSize.stripTrailingZeros() : null;
    this.tradingFeeCurrency = tradingFeeCurrency;
    this.marketOrderEnabled = marketOrderEnabled;
    this.contractValue = contractValue;
    this.status = status;
    this.listingDate = listingDate;
    this.delistingDate = delistingDate;
    this.expirationDate = expirationDate;
    this.assetClass = assetClass;
    this.underlyingSymbol = underlyingSymbol;
    this.marketRegion = marketRegion;
    this.tokenMultiplier = tokenMultiplier;
  }

  public InstrumentMetaData(
      BigDecimal tradingFee,
      FeeTier[] feeTiers,
      BigDecimal minimumAmount,
      BigDecimal maximumAmount,
      BigDecimal counterMinimumAmount,
      BigDecimal counterMaximumAmount,
      Integer priceScale,
      Integer volumeScale,
      BigDecimal amountStepSize,
      BigDecimal priceStepSize,
      Currency tradingFeeCurrency,
      boolean marketOrderEnabled,
      BigDecimal contractValue,
      InstrumentStatus status,
      Instant listingDate,
      Instant delistingDate,
      Instant expirationDate) {
    this(
        tradingFee,
        feeTiers,
        minimumAmount,
        maximumAmount,
        counterMinimumAmount,
        counterMaximumAmount,
        priceScale,
        volumeScale,
        amountStepSize,
        priceStepSize,
        tradingFeeCurrency,
        marketOrderEnabled,
        contractValue,
        status,
        listingDate,
        delistingDate,
        expirationDate,
        null,
        null,
        null,
        null);
  }
}
