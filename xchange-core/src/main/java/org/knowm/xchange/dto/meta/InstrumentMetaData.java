package org.knowm.xchange.dto.meta;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import lombok.Builder;
import lombok.Data;
import org.knowm.xchange.currency.Currency;

@Data
@Builder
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

  /** Normalised trading status of this instrument. Null for exchanges that report no status. */
  private final InstrumentStatus status;

  /** The exchange's original, uninterpreted status value. */
  private final String statusRaw;

  /** Order restriction while the instrument is still tradable. */
  private final OrderRestriction orderRestriction;

  /** Date the instrument was listed. */
  private final Instant listingDate;

  /** Date the instrument was (or will be) delisted. */
  private final Instant delistingDate;

  /** Date the instrument (e.g. a futures contract) expires. */
  private final Instant expirationDate;

  /** Whether the exchange applies special treatment to this instrument. */
  private final boolean specialTreatment;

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
      @JsonProperty("status_raw") String statusRaw,
      @JsonProperty("order_restriction") OrderRestriction orderRestriction,
      @JsonProperty("listing_date") Instant listingDate,
      @JsonProperty("delisting_date") Instant delistingDate,
      @JsonProperty("expiration_date") Instant expirationDate,
      @JsonProperty("special_treatment") boolean specialTreatment) {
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
    this.statusRaw = statusRaw;
    this.orderRestriction = orderRestriction;
    this.listingDate = listingDate;
    this.delistingDate = delistingDate;
    this.expirationDate = expirationDate;
    this.specialTreatment = specialTreatment;
  }

  /**
   * Tells whether new orders can currently be placed on this instrument: its {@code status} must be
   * {@link InstrumentStatus#TRADING} and it must not be restricted to cancellations only. Every
   * other {@link OrderRestriction} limits the order types, not the access to the instrument.
   *
   * <p>The two ways of not knowing the state are treated differently on purpose. A null {@code
   * status} — an exchange whose API carries no status at all, which is still most of them — is
   * treated as tradable, so the helper never turns into a trading ban for exchanges that simply
   * never report one. {@link InstrumentStatus#UNKNOWN} — the exchange did report a status, but this
   * library could not map it — is not tradable: vouching for an instrument whose state we failed to
   * read is the worse way to be wrong.
   *
   * <p>The value is derived from {@code status} and {@code orderRestriction}, so it is ignored by
   * JSON serialization: a read-only {@code tradable} key would make the metadata unreadable by
   * mappers that fail on unknown properties.
   *
   * @return true unless a known status or a cancel-only restriction blocks new orders
   */
  @JsonIgnore
  public boolean isTradable() {
    return (status == null || status == InstrumentStatus.TRADING)
        && (orderRestriction == null || orderRestriction != OrderRestriction.CANCEL_ONLY);
  }
}
