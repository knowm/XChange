package org.knowm.xchange.dto.meta;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.BaseExchange;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;

class InstrumentMetaDataTest {

  @Test
  void shouldBuildAndReturnNewFields() {
    InstrumentMetaData metaData =
        InstrumentMetaData.builder()
            .minimumAmount(new BigDecimal("0.001"))
            .priceScale(2)
            .status(InstrumentStatus.DELISTING)
            .statusRaw("settling")
            .orderRestriction(OrderRestriction.REDUCE_ONLY)
            .listingDate(Instant.parse("2024-01-01T00:00:00Z"))
            .delistingDate(Instant.parse("2024-06-01T00:00:00Z"))
            .expirationDate(Instant.parse("2024-06-30T00:00:00Z"))
            .specialTreatment(true)
            .build();

    assertThat(metaData.getMinimumAmount()).isEqualByComparingTo("0.001");
    assertThat(metaData.getPriceScale()).isEqualTo(2);
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getStatusRaw()).isEqualTo("settling");
    assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.REDUCE_ONLY);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.parse("2024-06-01T00:00:00Z"));
    assertThat(metaData.getExpirationDate()).isEqualTo(Instant.parse("2024-06-30T00:00:00Z"));
    assertThat(metaData.isSpecialTreatment()).isTrue();
  }

  @Test
  void isTradableTrueForTradingWithNoRestriction() {
    assertThat(InstrumentMetaData.builder().status(InstrumentStatus.TRADING).build().isTradable())
        .isTrue();
  }

  @Test
  void isTradableFalseForTradingWithCancelOnlyRestriction() {
    assertThat(
            InstrumentMetaData.builder()
                .status(InstrumentStatus.TRADING)
                .orderRestriction(OrderRestriction.CANCEL_ONLY)
                .build()
                .isTradable())
        .isFalse();
  }

  @Test
  void isTradableTrueForTradingWithOtherRestriction() {
    assertThat(
            InstrumentMetaData.builder()
                .status(InstrumentStatus.TRADING)
                .orderRestriction(OrderRestriction.POST_ONLY)
                .build()
                .isTradable())
        .isTrue();
  }

  @Test
  void isTradableFalseForHalted() {
    assertThat(InstrumentMetaData.builder().status(InstrumentStatus.HALTED).build().isTradable())
        .isFalse();
  }

  /**
   * An exchange that reports no status at all must not be read as banning trading: most exchanges
   * still report nothing, and every instrument of theirs would otherwise look untradeable.
   */
  @Test
  void isTradableTrueWhenStatusIsUnreported() {
    assertThat(InstrumentMetaData.builder().build().isTradable()).isTrue();
  }

  /**
   * A status the library could not map is a known-unknown: vouching for trading there is the worse
   * way to be wrong, so it stays untradeable even though an unreported status is tradeable.
   */
  @Test
  void isTradableFalseForUnknownStatus() {
    assertThat(InstrumentMetaData.builder().status(InstrumentStatus.UNKNOWN).build().isTradable())
        .isFalse();
  }

  /** A cancel-only restriction blocks new orders regardless of what the status says. */
  @Test
  void isTradableFalseWhenCancelOnlyEvenWithoutStatus() {
    assertThat(
            InstrumentMetaData.builder()
                .orderRestriction(OrderRestriction.CANCEL_ONLY)
                .build()
                .isTradable())
        .isFalse();
  }

  @Test
  void shouldDeserializeLegacyJsonWithoutNewFields() throws Exception {
    String json = "{\"price_scale\": 2, \"min_amount\": 0.0001}";

    InstrumentMetaData metaData =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .readValue(json, InstrumentMetaData.class);

    assertThat(metaData.getPriceScale()).isEqualTo(2);
    assertThat(metaData.getMinimumAmount()).isEqualByComparingTo("0.0001");
    assertThat(metaData.getStatus()).isNull();
    assertThat(metaData.getStatusRaw()).isNull();
    assertThat(metaData.getOrderRestriction()).isNull();
    assertThat(metaData.getListingDate()).isNull();
    assertThat(metaData.getDelistingDate()).isNull();
    assertThat(metaData.getExpirationDate()).isNull();
    assertThat(metaData.isSpecialTreatment()).isFalse();
    // an exchange resource that says nothing about status must keep its instruments tradable
    assertThat(metaData.isTradable()).isTrue();
  }

  @Test
  void shouldDeserializeJsonWithNewFields() throws Exception {
    String json =
        "{\"price_scale\": 2, \"min_amount\": 0.0001, \"status\": \"DELISTING\","
            + " \"status_raw\": \"settling\", \"order_restriction\": \"REDUCE_ONLY\","
            + " \"listing_date\": \"2024-01-01T00:00:00Z\", \"special_treatment\": true}";

    InstrumentMetaData metaData =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .readValue(json, InstrumentMetaData.class);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getStatusRaw()).isEqualTo("settling");
    assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.REDUCE_ONLY);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(metaData.isSpecialTreatment()).isTrue();
  }

  /**
   * The derived {@code isTradable()} getter must stay out of the JSON: a read-only {@code tradable}
   * key makes the metadata unreadable by a default {@link ObjectMapper}, which rejects unknown
   * properties.
   */
  @Test
  void shouldRoundTripThroughDefaultObjectMapper() throws Exception {
    InstrumentMetaData metaData =
        InstrumentMetaData.builder()
            .minimumAmount(new BigDecimal("0.0001"))
            .priceScale(2)
            .status(InstrumentStatus.DELISTING)
            .statusRaw("settling")
            .orderRestriction(OrderRestriction.REDUCE_ONLY)
            .listingDate(Instant.parse("2024-01-01T00:00:00Z"))
            .delistingDate(Instant.parse("2024-06-01T00:00:00Z"))
            .expirationDate(Instant.parse("2024-06-30T00:00:00Z"))
            .specialTreatment(true)
            .build();

    ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    String json = objectMapper.writeValueAsString(metaData);

    assertThat(json).doesNotContain("tradable");

    InstrumentMetaData parsed = objectMapper.readValue(json, InstrumentMetaData.class);

    assertThat(parsed.getPriceScale()).isEqualTo(2);
    assertThat(parsed.getMinimumAmount()).isEqualByComparingTo("0.0001");
    assertThat(parsed.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(parsed.getStatusRaw()).isEqualTo("settling");
    assertThat(parsed.getOrderRestriction()).isEqualTo(OrderRestriction.REDUCE_ONLY);
    assertThat(parsed.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(parsed.getDelistingDate()).isEqualTo(Instant.parse("2024-06-01T00:00:00Z"));
    assertThat(parsed.getExpirationDate()).isEqualTo(Instant.parse("2024-06-30T00:00:00Z"));
    assertThat(parsed.isSpecialTreatment()).isTrue();
    assertThat(parsed.isTradable()).isEqualTo(metaData.isTradable());
  }

  /**
   * Goes through the production metadata-loading path ({@link BaseExchange#loadExchangeMetaData})
   * to pin that its {@code ObjectMapper} is configured to deserialize {@link Instant} (the {@code
   * JavaTimeModule} registration) and enum status fields from an exchange metadata JSON.
   */
  @Test
  void loadMetaDataShouldParseStatusAndListingDate() {
    String json =
        "{\"currency_pairs\": {\"BTC/USD\": {"
            + "\"price_scale\": 2, \"status\": \"TRADING\","
            + " \"listing_date\": \"2024-01-01T00:00:00Z\"}}}";

    TestExchange exchange = new TestExchange();
    exchange.load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    InstrumentMetaData metaData =
        exchange.getExchangeMetaData().getInstruments().get(CurrencyPair.BTC_USD);

    assertThat(metaData.getPriceScale()).isEqualTo(2);
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
  }

  /** Minimal {@link BaseExchange} subclass exposing the protected metadata-loading path. */
  private static class TestExchange extends BaseExchange {

    @Override
    protected void initServices() {}

    @Override
    public ExchangeSpecification getDefaultExchangeSpecification() {
      return new ExchangeSpecification(TestExchange.class);
    }

    void load(InputStream is) {
      loadExchangeMetaData(is);
    }
  }
}
