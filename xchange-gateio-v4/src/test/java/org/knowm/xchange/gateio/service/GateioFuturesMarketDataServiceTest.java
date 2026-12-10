package org.knowm.xchange.gateio.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.marketdata.FundingRate;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.gateio.GateioExchange;
import org.knowm.xchange.gateio.GateioExchangeWiremock;
import org.knowm.xchange.gateio.dto.GateioExchangeType;
import org.knowm.xchange.gateio.dto.marketdata.GateioFundingInfo;
import org.knowm.xchange.gateio.dto.marketdata.GateioFundingRateHistory;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.params.DefaultCandleStickParam;

class GateioFuturesMarketDataServiceTest extends GateioExchangeWiremock {

  GateioMarketDataService gateioMarketDataService;
  FuturesContract btcUsdt = new FuturesContract("BTC/USDT/PERP");

  @BeforeEach
  void setUp() throws IOException {
    exchange
        .getExchangeSpecification()
        .setExchangeSpecificParametersItem(
            GateioExchange.EXCHANGE_TYPE, GateioExchangeType.FUTURES);
    exchange.remoteInit();
    gateioMarketDataService = (GateioMarketDataService) exchange.getMarketDataService();
  }

  @Test
  void getTicker_valid_futures() throws Exception {
    Ticker actual = gateioMarketDataService.getTicker(btcUsdt);

    assertThat(actual.getInstrument()).isEqualTo(btcUsdt);
    assertThat(actual.getLast()).isEqualByComparingTo(new BigDecimal("6432"));
    assertThat(actual.getAsk()).isEqualByComparingTo(new BigDecimal("34217.9"));
    assertThat(actual.getAskSize()).isEqualByComparingTo(new BigDecimal("1000"));
    assertThat(actual.getBid()).isEqualByComparingTo(new BigDecimal("34089.7"));
    assertThat(actual.getBidSize()).isEqualByComparingTo(new BigDecimal("100"));
    assertThat(actual.getHigh()).isEqualByComparingTo(new BigDecimal("6790"));
    assertThat(actual.getLow()).isEqualByComparingTo(new BigDecimal("6278"));
    assertThat(actual.getVolume())
        .isEqualByComparingTo(new BigDecimal("184040233284").multiply(new BigDecimal("0.0001")));
    assertThat(actual.getQuoteVolume()).isEqualByComparingTo(new BigDecimal("184040233284"));
    assertThat(actual.getPercentageChange()).isEqualByComparingTo(new BigDecimal("4.43"));
  }

  @Test
  void getCandleStickData_valid_futures() throws Exception {
    CandleStickData actual =
        gateioMarketDataService.getCandleStickData(
            btcUsdt, new DefaultCandleStickParam(null, null, 3600));

    assertThat(actual.getInstrument()).isEqualTo(btcUsdt);
    assertThat(actual.getCandleSticks()).hasSize(1);
    assertThat(actual.getCandleSticks().get(0).getOpen()).isEqualTo(new BigDecimal("100"));
    assertThat(actual.getCandleSticks().get(0).getHigh()).isEqualTo(new BigDecimal("110"));
    assertThat(actual.getCandleSticks().get(0).getLow()).isEqualTo(new BigDecimal("90"));
    assertThat(actual.getCandleSticks().get(0).getClose()).isEqualTo(new BigDecimal("105"));
    assertThat(actual.getCandleSticks().get(0).getVolume())
        .isEqualByComparingTo(new BigDecimal("0.001"));
    assertThat(actual.getCandleSticks().get(0).getTimestamp())
        .isEqualTo(Instant.ofEpochSecond(1600000000L));
  }

  @Test
  void getMetaDataByInstrument_returnsEveryContractTheExchangeReported() {
    Map<Instrument, InstrumentMetaData> instruments =
        exchange.getExchangeMetaData().getInstruments();

    assertThat(instruments).containsKey(new FuturesContract("ETH/USDT/PERP"));
  }

  @Test
  void getMetaDataByInstrument_describesADuplicatedContractNameFromASingleEntry() {
    FuturesContract ethUsdt = new FuturesContract("ETH/USDT/PERP");

    InstrumentMetaData metaData = exchange.getExchangeMetaData().getInstruments().get(ethUsdt);
    GateioFundingInfo fundingInfo = gateioMarketDataService.getFundingRateInfoMap().get(ethUsdt);

    assertThat(metaData.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.01"));
    assertThat(fundingInfo.getFunding_interval()).isEqualTo(FundingRate.FundingRateInterval.H4);
    assertThat(fundingInfo.getFunding_next_apply()).isEqualTo(Instant.ofEpochSecond(1610006400L));
  }

  @Test
  void getFundingRateHistory_valid() throws Exception {
    List<GateioFundingRateHistory> actual =
        gateioMarketDataService.getFundingRateHistory(btcUsdt, null, null, null);

    assertThat(actual).hasSize(2);
    assertThat(actual.get(0).getRate()).isEqualTo("0.0001");
    assertThat(actual.get(0).getTimestamp().getEpochSecond()).isEqualTo(1684100000L);
    assertThat(actual.get(1).getRate()).isEqualTo("0.0002");
    assertThat(actual.get(1).getTimestamp().getEpochSecond()).isEqualTo(1684103600L);
  }
}
