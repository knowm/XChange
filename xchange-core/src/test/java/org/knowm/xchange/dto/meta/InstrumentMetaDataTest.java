package org.knowm.xchange.dto.meta;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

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
  void isTradableFalseForTradingWithOtherRestriction() {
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

  @Test
  void isTradableFalseWhenStatusIsNull() {
    assertThat(InstrumentMetaData.builder().build().isTradable()).isFalse();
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
    assertThat(metaData.isTradable()).isFalse();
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
}
