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
            .listingDate(Instant.parse("2024-01-01T00:00:00Z"))
            .delistingDate(Instant.parse("2024-06-01T00:00:00Z"))
            .expirationDate(Instant.parse("2024-06-30T00:00:00Z"))
            .build();

    assertThat(metaData.getMinimumAmount()).isEqualByComparingTo("0.001");
    assertThat(metaData.getPriceScale()).isEqualTo(2);
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.parse("2024-06-01T00:00:00Z"));
    assertThat(metaData.getExpirationDate()).isEqualTo(Instant.parse("2024-06-30T00:00:00Z"));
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
    assertThat(metaData.getListingDate()).isNull();
    assertThat(metaData.getDelistingDate()).isNull();
    assertThat(metaData.getExpirationDate()).isNull();
    assertThat(metaData.getAssetClass()).isNull();
    assertThat(metaData.getUnderlyingSymbol()).isNull();
    assertThat(metaData.getMarketRegion()).isNull();
    assertThat(metaData.getTokenMultiplier()).isNull();
  }

  @Test
  void shouldDeserializeJsonWithNewFields() throws Exception {
    String json =
        "{\"price_scale\": 2, \"min_amount\": 0.0001, \"status\": \"DELISTING\","
            + " \"listing_date\": \"2024-01-01T00:00:00Z\","
            + " \"delisting_date\": \"2024-06-01T00:00:00Z\","
            + " \"expiration_date\": \"2024-06-30T00:00:00Z\"}";

    InstrumentMetaData metaData =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .readValue(json, InstrumentMetaData.class);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.parse("2024-06-01T00:00:00Z"));
    assertThat(metaData.getExpirationDate()).isEqualTo(Instant.parse("2024-06-30T00:00:00Z"));
  }

  @Test
  void shouldRoundTripThroughDefaultObjectMapper() throws Exception {
    InstrumentMetaData metaData =
        InstrumentMetaData.builder()
            .minimumAmount(new BigDecimal("0.0001"))
            .priceScale(2)
            .status(InstrumentStatus.DELISTING)
            .listingDate(Instant.parse("2024-01-01T00:00:00Z"))
            .delistingDate(Instant.parse("2024-06-01T00:00:00Z"))
            .expirationDate(Instant.parse("2024-06-30T00:00:00Z"))
            .assetClass(InstrumentAssetClass.EQUITY)
            .underlyingSymbol("AAPL")
            .marketRegion(MarketRegion.US)
            .tokenMultiplier(new BigDecimal("1.0038"))
            .build();

    ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    String json = objectMapper.writeValueAsString(metaData);

    assertThat(json).contains("\"assetClass\":\"EQUITY\"");
    assertThat(json).contains("\"underlyingSymbol\":\"AAPL\"");
    assertThat(json).contains("\"marketRegion\":\"US\"");
    assertThat(json).contains("\"tokenMultiplier\":1.0038");

    InstrumentMetaData parsed = objectMapper.readValue(json, InstrumentMetaData.class);

    assertThat(parsed.getPriceScale()).isEqualTo(2);
    assertThat(parsed.getMinimumAmount()).isEqualByComparingTo("0.0001");
    assertThat(parsed.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(parsed.getListingDate()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
    assertThat(parsed.getDelistingDate()).isEqualTo(Instant.parse("2024-06-01T00:00:00Z"));
    assertThat(parsed.getExpirationDate()).isEqualTo(Instant.parse("2024-06-30T00:00:00Z"));
    assertThat(parsed.getAssetClass()).isEqualTo(InstrumentAssetClass.EQUITY);
    assertThat(parsed.getUnderlyingSymbol()).isEqualTo("AAPL");
    assertThat(parsed.getMarketRegion()).isEqualTo(MarketRegion.US);
    assertThat(parsed.getTokenMultiplier()).isEqualByComparingTo("1.0038");
  }

  /**
   * Goes through the production metadata-loading path ({@code BaseExchange#loadExchangeMetaData})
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

  @Test
  void shouldBuildWithAssetClassificationFields() {
    InstrumentMetaData metaData =
        InstrumentMetaData.builder()
            .assetClass(InstrumentAssetClass.EQUITY)
            .underlyingSymbol("AAPL")
            .marketRegion(MarketRegion.US)
            .tokenMultiplier(new BigDecimal("1.0038023030588032"))
            .build();

    assertThat(metaData.getAssetClass()).isEqualTo(InstrumentAssetClass.EQUITY);
    assertThat(metaData.getUnderlyingSymbol()).isEqualTo("AAPL");
    assertThat(metaData.getMarketRegion()).isEqualTo(MarketRegion.US);
    assertThat(metaData.getTokenMultiplier()).isEqualByComparingTo("1.0038023030588032");
  }

  @Test
  void shouldLeaveAssetClassificationFieldsNullByDefault() {
    InstrumentMetaData metaData = InstrumentMetaData.builder().build();

    assertThat(metaData.getAssetClass()).isNull();
    assertThat(metaData.getUnderlyingSymbol()).isNull();
    assertThat(metaData.getMarketRegion()).isNull();
    assertThat(metaData.getTokenMultiplier()).isNull();
  }

  @Test
  void shouldDeserializeAssetFieldsAndUnknownEnums() throws Exception {
    String json =
        "{\"asset_class\": \"UNKNOWN\", \"underlying_symbol\": \"TSLA\","
            + " \"market_region\": \"UNKNOWN\", \"token_multiplier\": 1.0}";

    InstrumentMetaData metaData =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .readValue(json, InstrumentMetaData.class);

    assertThat(metaData.getAssetClass()).isEqualTo(InstrumentAssetClass.UNKNOWN);
    assertThat(metaData.getUnderlyingSymbol()).isEqualTo("TSLA");
    assertThat(metaData.getMarketRegion()).isEqualTo(MarketRegion.UNKNOWN);
    assertThat(metaData.getTokenMultiplier()).isEqualByComparingTo("1");
  }

  @Test
  void shouldDeserializeExplicitNullAssetFields() throws Exception {
    String json =
        "{\"asset_class\": null, \"underlying_symbol\": null,"
            + " \"market_region\": null, \"token_multiplier\": null}";

    InstrumentMetaData metaData =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .readValue(json, InstrumentMetaData.class);

    assertThat(metaData.getAssetClass()).isNull();
    assertThat(metaData.getUnderlyingSymbol()).isNull();
    assertThat(metaData.getMarketRegion()).isNull();
    assertThat(metaData.getTokenMultiplier()).isNull();
  }

  @Test
  void shouldKeepLegacyConstructorCompatible() {
    InstrumentMetaData metaData =
        new InstrumentMetaData(
            null, null, null, null, null, null, null, null, null, null, null, false, null, null,
            null, null, null);

    assertThat(metaData.getAssetClass()).isNull();
    assertThat(metaData.getUnderlyingSymbol()).isNull();
    assertThat(metaData.getMarketRegion()).isNull();
    assertThat(metaData.getTokenMultiplier()).isNull();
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
