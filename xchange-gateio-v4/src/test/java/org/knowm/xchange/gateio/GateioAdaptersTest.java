package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.gateio.dto.marketdata.GateioCurrencyPairDetails;
import org.knowm.xchange.gateio.dto.marketdata.GateioFuturesCandlestick;
import org.knowm.xchange.gateio.dto.marketdata.GateioInstrumentDetails;
import org.knowm.xchange.gateio.dto.marketdata.GateioSpotCandlestick;
import org.knowm.xchange.utils.ObjectMapperHelper;

class GateioAdaptersTest {

  @Test
  void toCandleStickDataSpotFutures() throws Exception {
    try (InputStream is =
        getClass().getResourceAsStream("/__files/api_v4_futures_candlesticks.json")) {
      assertThat(is).isNotNull();
      GateioFuturesCandlestick[] candlesticks =
          ObjectMapperHelper.readValue(
              new String(is.readAllBytes()), GateioFuturesCandlestick[].class);

      FuturesContract instrument = new FuturesContract("BTC/USDT/PERP");
      CandleStickData candleStickData =
          GateioAdapters.toCandleStickDataFutures(
              Arrays.asList(candlesticks), instrument, new BigDecimal("0.0001"));

      assertThat(candleStickData.getInstrument()).isEqualTo(instrument);
      assertThat(candleStickData.getCandleSticks()).hasSize(1);
      assertThat(candleStickData.getCandleSticks().get(0).getOpen())
          .isEqualTo(new BigDecimal("100"));
      assertThat(candleStickData.getCandleSticks().get(0).getHigh())
          .isEqualTo(new BigDecimal("110"));
      assertThat(candleStickData.getCandleSticks().get(0).getLow()).isEqualTo(new BigDecimal("90"));
      assertThat(candleStickData.getCandleSticks().get(0).getClose())
          .isEqualTo(new BigDecimal("105"));
      assertThat(candleStickData.getCandleSticks().get(0).getVolume())
          .isEqualTo(new BigDecimal("0.001"));
      assertThat(candleStickData.getCandleSticks().get(0).getQuotaVolume())
          .isEqualTo(new BigDecimal("1000"));
    }
  }

  @Test
  void toCandleStickDataSpotSpot() throws Exception {
    try (InputStream is =
        getClass().getResourceAsStream("/__files/api_v4_spot_candlesticks.json")) {
      assertThat(is).isNotNull();
      GateioSpotCandlestick[] candlesticks =
          ObjectMapperHelper.readValue(
              new String(is.readAllBytes()), GateioSpotCandlestick[].class);

      CurrencyPair instrument = CurrencyPair.BTC_USDT;
      CandleStickData candleStickData =
          GateioAdapters.toCandleStickDataSpot(Arrays.asList(candlesticks), instrument);

      assertThat(candleStickData.getInstrument()).isEqualTo(instrument);
      assertThat(candleStickData.getCandleSticks()).hasSize(1);
      assertThat(candleStickData.getCandleSticks().get(0).getOpen())
          .isEqualTo(new BigDecimal("100"));
      assertThat(candleStickData.getCandleSticks().get(0).getHigh())
          .isEqualTo(new BigDecimal("110"));
      assertThat(candleStickData.getCandleSticks().get(0).getLow()).isEqualTo(new BigDecimal("90"));
      assertThat(candleStickData.getCandleSticks().get(0).getClose())
          .isEqualTo(new BigDecimal("105"));
      assertThat(candleStickData.getCandleSticks().get(0).getVolume())
          .isEqualTo(new BigDecimal("1000"));
      assertThat(candleStickData.getCandleSticks().get(0).getQuotaVolume())
          .isEqualTo(new BigDecimal("10"));
    }
  }

  @Test
  void currencyPairToInstrumentMetaDataSpotStepSizes() throws Exception {
    try (InputStream is =
        getClass().getResourceAsStream("/__files/api_v4_spot_currency_pairs.json")) {
      assertThat(is).isNotNull();
      GateioCurrencyPairDetails[] detailsArray =
          ObjectMapperHelper.readValue(
              new String(is.readAllBytes()), GateioCurrencyPairDetails[].class);

      GateioCurrencyPairDetails btcUsdt =
          Arrays.stream(detailsArray)
              .filter(details -> "BTC_USDT".equals(details.getId()))
              .findFirst()
              .orElseThrow();

      InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(btcUsdt);

      assertThat(metaData.getAmountStepSize()).isEqualByComparingTo(new BigDecimal("0.0001"));
      assertThat(metaData.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.1"));
    }
  }

  @Test
  void currencyPairToInstrumentMetaDataSpotWithoutPrecision() {
    GateioCurrencyPairDetails details =
        GateioCurrencyPairDetails.builder().asset("BTC").quote("USDT").build();

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getAmountStepSize()).isNull();
    assertThat(metaData.getPriceStepSize()).isNull();
  }

  @Test
  void currencyPairToInstrumentMetaDataSpotWholeNumbersPrecision() {
    GateioCurrencyPairDetails details =
        GateioCurrencyPairDetails.builder()
            .asset("ACE")
            .quote("USDT")
            .assetScale(0)
            .quoteScale(5)
            .build();

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getAmountStepSize()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(metaData.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.00001"));
  }

  @Test
  void currencyPairToInstrumentMetaDataSpotMarketOrderEnabled() {
    GateioCurrencyPairDetails details =
        GateioCurrencyPairDetails.builder().asset("BTC").quote("USDT").build();

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.isMarketOrderEnabled()).isTrue();
  }

  @Test
  void instrumentToInstrumentMetaDataFuturesMarketOrderEnabled() throws Exception {
    try (InputStream is =
        getClass().getResourceAsStream("/__files/api_v4_instrument_details.json")) {
      assertThat(is).isNotNull();
      GateioInstrumentDetails[] detailsArray =
          ObjectMapperHelper.readValue(
              new String(is.readAllBytes()), GateioInstrumentDetails[].class);

      GateioInstrumentDetails btcUsdt =
          Arrays.stream(detailsArray)
              .filter(details -> "BTC_USDT".equals(details.getName()))
              .findFirst()
              .orElseThrow();

      InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(btcUsdt);

      assertThat(metaData.isMarketOrderEnabled()).isTrue();
    }
  }

  @Test
  void instrumentToInstrumentMetaData() throws Exception {
    try (InputStream is =
        getClass().getResourceAsStream("/__files/api_v4_instrument_details.json")) {
      assertThat(is).isNotNull();
      GateioInstrumentDetails[] detailsArray =
          ObjectMapperHelper.readValue(
              new String(is.readAllBytes()), GateioInstrumentDetails[].class);
      GateioInstrumentDetails details = detailsArray[0];

      InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

      assertThat(metaData.getTradingFee()).isEqualByComparingTo(new BigDecimal("0.00075"));
      assertThat(metaData.getMinimumAmount()).isEqualByComparingTo(new BigDecimal("0.0001"));
      assertThat(metaData.getMaximumAmount()).isEqualByComparingTo(new BigDecimal("100"));
      assertThat(metaData.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.1"));
      assertThat(metaData.getAmountStepSize()).isEqualByComparingTo(new BigDecimal("0.0001"));
      assertThat(metaData.getVolumeScale()).isEqualTo(4);
      assertThat(metaData.getPriceScale()).isEqualTo(1);
      assertThat(metaData.getContractValue()).isEqualByComparingTo(new BigDecimal("0.0001"));
    }
  }
}
