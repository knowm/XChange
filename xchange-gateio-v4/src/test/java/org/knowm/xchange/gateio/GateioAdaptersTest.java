package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.dto.meta.OrderRestriction;
import org.knowm.xchange.dto.trade.UserTrade;
import org.knowm.xchange.gateio.dto.marketdata.GateioCurrencyPairDetails;
import org.knowm.xchange.gateio.dto.marketdata.GateioFuturesCandlestick;
import org.knowm.xchange.gateio.dto.marketdata.GateioInstrumentDetails;
import org.knowm.xchange.gateio.dto.marketdata.GateioSpotCandlestick;
import org.knowm.xchange.gateio.dto.trade.GateioSpotOrderResponse;
import org.knowm.xchange.gateio.dto.trade.GateioUserTradeRaw;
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

      // "trading" status overridden to DELISTING by in_delisting=true
      assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
      assertThat(metaData.getStatusRaw()).isEqualTo("trading");
      assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.REDUCE_ONLY);
      // contract dates arrive as unix SECONDS from the live API, never as milliseconds
      assertThat(metaData.getListingDate()).isEqualTo(Instant.ofEpochSecond(1658408400L));
      assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochSecond(1704067200L));
      assertThat(metaData.getExpirationDate()).isNull();
      assertThat(metaData.isSpecialTreatment()).isFalse();
      assertThat(metaData.isTradable()).isFalse();
      assertThat(metaData.isMarketOrderEnabled()).isTrue();
    }
  }

  @Test
  void toOrderSpotFeePaidInGateToken() {
    // a real spot.orders update for an account with GT deduction enabled: `fee` is reported as
    // zero in the traded currency and the fee actually paid in GateToken is in `gt_fee`
    GateioSpotOrderResponse response =
        GateioSpotOrderResponse.builder()
            .id("1176174439818")
            .clientOrderId("t-1796270981419395")
            .createdAt(Instant.ofEpochMilli(1796270981634L))
            .status("finish")
            .currencyPair(new CurrencyPair("SOL", "USDT"))
            .type("market")
            .account("unified")
            .side(OrderType.BID)
            .amount(new BigDecimal("5.06"))
            .price(BigDecimal.ZERO)
            .timeInForce("ioc")
            .amountLeftToFill(new BigDecimal("0.0697"))
            .filledAmount(new BigDecimal("0.07"))
            .filledTotalQuote(new BigDecimal("4.9903"))
            .avgDealPrice(new BigDecimal("71.29"))
            .fee(BigDecimal.ZERO)
            .feeCurrency(Currency.SOL)
            .gtFee(new BigDecimal("0.00062204019607843137"))
            .gtDiscount(true)
            .finishAs("filled")
            .build();

    Order order = GateioAdapters.toOrder(response);

    assertThat(order.getFee()).isEqualByComparingTo(new BigDecimal("0.00062204019607843137"));
    assertThat(order.getFeeCurrency()).isEqualTo(Currency.GT);
  }

  @Test
  void toOrderSpotFeeWithoutGateTokenDeductionIsUnchanged() {
    GateioSpotOrderResponse response =
        GateioSpotOrderResponse.builder()
            .id("342251629898")
            .clientOrderId("t-valid-market-buy-order")
            .createdAt(Instant.ofEpochMilli(1685830058451L))
            .status("finish")
            .currencyPair(CurrencyPair.BTC_USDT)
            .type("market")
            .account("spot")
            .side(OrderType.BID)
            .amount(new BigDecimal("20"))
            .price(BigDecimal.ZERO)
            .timeInForce("ioc")
            .amountLeftToFill(new BigDecimal("1.07319"))
            .filledAmount(new BigDecimal("1"))
            .filledTotalQuote(new BigDecimal("18.92681"))
            .avgDealPrice(new BigDecimal("27038.3"))
            .fee(new BigDecimal("0.0000014"))
            .feeCurrency(Currency.BTC)
            .gtFee(BigDecimal.ZERO)
            .gtDiscount(false)
            .finishAs("filled")
            .build();

    Order order = GateioAdapters.toOrder(response);

    assertThat(order.getFee()).isEqualByComparingTo(new BigDecimal("0.0000014"));
    assertThat(order.getFeeCurrency()).isEqualTo(Currency.BTC);
  }

  @Test
  void toUserTradeFeePaidInGateToken() {
    GateioUserTradeRaw raw =
        GateioUserTradeRaw.builder()
            .id(6068789332L)
            .timeMs(Instant.ofEpochMilli(1691702286356L))
            .currencyPair(CurrencyPair.BTC_USDT)
            .side(OrderType.ASK)
            .amount(new BigDecimal("0.00005"))
            .price(new BigDecimal("29447.2"))
            .orderId(381064942553L)
            .fee(BigDecimal.ZERO)
            .feeCurrency(Currency.BTC)
            .gtFee(new BigDecimal("0.00062204019607843137"))
            .build();

    UserTrade userTrade = GateioAdapters.toUserTrade(raw);

    assertThat(userTrade.getFeeAmount())
        .isEqualByComparingTo(new BigDecimal("0.00062204019607843137"));
    assertThat(userTrade.getFeeCurrency()).isEqualTo(Currency.GT);
  }

  @Test
  void toUserTradeFeeWithoutGateTokenDeductionIsUnchanged() {
    GateioUserTradeRaw raw =
        GateioUserTradeRaw.builder()
            .id(6068789332L)
            .timeMs(Instant.ofEpochMilli(1691702286356L))
            .currencyPair(CurrencyPair.BTC_USDT)
            .side(OrderType.ASK)
            .amount(new BigDecimal("0.00005"))
            .price(new BigDecimal("29447.2"))
            .orderId(381064942553L)
            .fee(new BigDecimal("0.00294472"))
            .feeCurrency(Currency.USDT)
            .gtFee(BigDecimal.ZERO)
            .build();

    UserTrade userTrade = GateioAdapters.toUserTrade(raw);

    assertThat(userTrade.getFeeAmount()).isEqualByComparingTo(new BigDecimal("0.00294472"));
    assertThat(userTrade.getFeeCurrency()).isEqualTo(Currency.USDT);
  }

  @Test
  void instrumentToInstrumentMetaData_circuitBreaker() {
    GateioInstrumentDetails details =
        GateioInstrumentDetails.builder()
            .status("circuit_breaker")
            .inDelisting(false)
            .quantoMultiplier(new BigDecimal("0.0001"))
            .takerFeeRate(new BigDecimal("0.00075"))
            .orderSizeMin(BigDecimal.ONE)
            .orderSizeMax(BigDecimal.TEN)
            .orderPriceRound(new BigDecimal("0.1"))
            .build();

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.HALTED);
    assertThat(metaData.getStatusRaw()).isEqualTo("circuit_breaker");
    assertThat(metaData.getOrderRestriction()).isNull();
  }

  @Test
  void instrumentToInstrumentMetaData_delistingAllowsOnlyReduceOnly() throws Exception {
    String json = futuresJson("delisting", 1658408400L, 1796785200L, null);
    GateioInstrumentDetails details =
        ObjectMapperHelper.readValue(json, GateioInstrumentDetails.class);

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.REDUCE_ONLY);
  }

  @Test
  void instrumentToInstrumentMetaData_delistedFallsBackToDelistedTime() {
    GateioInstrumentDetails details =
        GateioInstrumentDetails.builder()
            .status("delisted")
            .inDelisting(false)
            .quantoMultiplier(new BigDecimal("0.0001"))
            .takerFeeRate(new BigDecimal("0.00075"))
            .orderSizeMin(BigDecimal.ONE)
            .orderSizeMax(BigDecimal.TEN)
            .orderPriceRound(new BigDecimal("0.1"))
            .delistedTime(Instant.ofEpochSecond(1704067200L))
            .build();

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochSecond(1704067200L));
  }

  /**
   * Gate reports {@code delisting_time: 0} for a contract with no scheduled delisting, so an
   * already-delisted contract must still fall back to {@code delisted_time}.
   */
  @Test
  void instrumentToInstrumentMetaData_delistedFallsBackWhenDelistingTimeIsZero() throws Exception {
    String json = futuresJson("delisted", 1658408400L, 0L, 1796785200L);
    GateioInstrumentDetails details =
        ObjectMapperHelper.readValue(json, GateioInstrumentDetails.class);

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochSecond(1796785200L));
  }

  /**
   * Gate reports the contract lifecycle times as unix SECONDS, so an already-delisted contract must
   * read its {@code delisted_time} back as seconds and never as a 1970 millisecond value.
   */
  @Test
  void instrumentToInstrumentMetaData_readsContractTimesAsEpochSeconds() throws Exception {
    String json = futuresJson("delisted", 1658408400L, null, 1796785200L);
    GateioInstrumentDetails details =
        ObjectMapperHelper.readValue(json, GateioInstrumentDetails.class);

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getListingDate()).isEqualTo(Instant.ofEpochSecond(1658408400L));
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochSecond(1796785200L));
  }

  @Test
  void instrumentToInstrumentMetaData_epochZeroDatesAreNull() throws Exception {
    // Gate signals "no date" with epoch zero in contract details; it must not become a 1970
    // timestamp
    String json = futuresJson("delisted", 0L, 0L, 0L);
    GateioInstrumentDetails details =
        ObjectMapperHelper.readValue(json, GateioInstrumentDetails.class);

    InstrumentMetaData metaData = GateioAdapters.instrumentToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(metaData.getListingDate()).isNull();
    assertThat(metaData.getDelistingDate()).isNull();
  }

  /**
   * Builds a contract payload with the fields {@code instrumentToInstrumentMetaData} relies on,
   * plus the lifecycle times under test. A null timestamp leaves the property out of the JSON
   * entirely.
   */
  private static String futuresJson(
      String status, Long launchTime, Long delistingTime, Long delistedTime) {
    StringBuilder json =
        new StringBuilder()
            .append('{')
            .append("\"name\":\"BTC_USDT\",")
            .append("\"quanto_multiplier\":\"0.0001\",")
            .append("\"taker_fee_rate\":\"0.00075\",")
            .append("\"order_size_min\":\"1\",")
            .append("\"order_size_max\":\"10\",")
            .append("\"order_price_round\":\"0.1\",")
            .append("\"in_delisting\":false,")
            .append("\"status\":\"")
            .append(status)
            .append('"');
    if (launchTime != null) {
      json.append(",\"launch_time\":").append(launchTime);
    }
    if (delistingTime != null) {
      json.append(",\"delisting_time\":").append(delistingTime);
    }
    if (delistedTime != null) {
      json.append(",\"delisted_time\":").append(delistedTime);
    }
    return json.append('}').toString();
  }

  @Test
  void currencyPairToInstrumentMetaData_sellable() throws Exception {
    // delisting_time arrives as unix SECONDS from the live API
    String json =
        "{\"id\":\"BTC_USDT\",\"base\":\"BTC\",\"quote\":\"USDT\",\"fee\":\"0.2\","
            + "\"min_base_amount\":\"0.0001\",\"min_quote_amount\":\"1\","
            + "\"max_base_amount\":\"1000\",\"max_quote_amount\":\"5000000\","
            + "\"amount_precision\":4,\"precision\":1,"
            + "\"trade_status\":\"sellable\",\"sell_start\":1608782400,\"buy_start\":1608789600,"
            + "\"delisting_time\":1796785200,\"type\":\"normal\",\"st_tag\":true}";
    GateioCurrencyPairDetails details =
        ObjectMapperHelper.readValue(json, GateioCurrencyPairDetails.class);

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getStatusRaw()).isEqualTo("sellable");
    assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.SELL_ONLY);
    assertThat(metaData.getMaximumAmount()).isEqualByComparingTo(new BigDecimal("1000"));
    assertThat(metaData.getCounterMaximumAmount()).isEqualByComparingTo(new BigDecimal("5000000"));
    assertThat(metaData.getListingDate()).isEqualTo(Instant.ofEpochSecond(1608782400L));
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochSecond(1796785200L));
    assertThat(metaData.getExpirationDate()).isNull();
    assertThat(metaData.isSpecialTreatment()).isTrue();
    assertThat(metaData.isTradable()).isTrue();
    assertThat(metaData.isMarketOrderEnabled()).isTrue();
  }

  /**
   * Gate reports the spot pair {@code fee} in percent: the same 0,2% the {@code /spot/fee} endpoint
   * returns as {@code 0.002}. {@code tradingFee} is a fraction, so the value must be rescaled.
   */
  @Test
  void currencyPairToInstrumentMetaData_spotFeeIsAPercentage() throws Exception {
    String json =
        "{\"id\":\"BTC_USDT\",\"base\":\"BTC\",\"quote\":\"USDT\",\"fee\":\"0.2\","
            + "\"trade_status\":\"tradable\",\"type\":\"normal\"}";
    GateioCurrencyPairDetails details =
        ObjectMapperHelper.readValue(json, GateioCurrencyPairDetails.class);

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getTradingFee()).isEqualByComparingTo(new BigDecimal("0.002"));
  }

  @Test
  void currencyPairToInstrumentMetaData_absentFeeStaysNull() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder().tradeStatus("tradable").build());

    assertThat(metaData.getTradingFee()).isNull();
  }

  /**
   * Gate leaves {@code sell_start} at zero for pairs whose trading opened on the buy side, so the
   * listing date falls back to {@code buy_start} instead of becoming null.
   */
  @Test
  void currencyPairToInstrumentMetaData_listingDateFallsBackToBuyStart() throws Exception {
    String json =
        "{\"id\":\"BTC_USDT\",\"base\":\"BTC\",\"quote\":\"USDT\",\"fee\":\"0.2\","
            + "\"trade_status\":\"tradable\",\"type\":\"normal\",\"sell_start\":0,"
            + "\"buy_start\":1608789600}";
    GateioCurrencyPairDetails details =
        ObjectMapperHelper.readValue(json, GateioCurrencyPairDetails.class);

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getListingDate()).isEqualTo(Instant.ofEpochSecond(1608789600L));
  }

  @Test
  void currencyPairToInstrumentMetaData_epochZeroDatesAreNull() throws Exception {
    // Gate signals "no date" with epoch zero in pair details; it must not become a 1970 timestamp
    String json =
        "{\"id\":\"BTC_USDT\",\"base\":\"BTC\",\"quote\":\"USDT\",\"fee\":\"0.2\","
            + "\"min_base_amount\":\"0.0001\",\"min_quote_amount\":\"1\","
            + "\"amount_precision\":4,\"precision\":1,"
            + "\"trade_status\":\"tradable\",\"sell_start\":0,\"buy_start\":0,"
            + "\"delisting_time\":0,\"type\":\"normal\"}";
    GateioCurrencyPairDetails details =
        ObjectMapperHelper.readValue(json, GateioCurrencyPairDetails.class);

    InstrumentMetaData metaData = GateioAdapters.currencyPairToInstrumentMetaData(details);

    assertThat(metaData.getListingDate()).isNull();
    assertThat(metaData.getDelistingDate()).isNull();
  }

  @Test
  void currencyPairToInstrumentMetaData_tradable() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder().tradeStatus("tradable").type("normal").build());

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getStatusRaw()).isEqualTo("tradable");
    assertThat(metaData.getOrderRestriction()).isNull();
    assertThat(metaData.isSpecialTreatment()).isFalse();
    assertThat(metaData.isTradable()).isTrue();
  }

  @Test
  void currencyPairToInstrumentMetaData_buyable() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder().tradeStatus("buyable").type("normal").build());

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getOrderRestriction()).isEqualTo(OrderRestriction.BUY_ONLY);
    assertThat(metaData.isTradable()).isTrue();
  }

  @Test
  void currencyPairToInstrumentMetaData_untradablePremarketIsPendingListing() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder()
                .tradeStatus("untradable")
                .type("premarket")
                .build());

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(metaData.getStatusRaw()).isEqualTo("untradable");
    assertThat(metaData.getOrderRestriction()).isNull();
    assertThat(metaData.isTradable()).isFalse();
  }

  @Test
  void currencyPairToInstrumentMetaData_untradableNormalIsHalted() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder().tradeStatus("untradable").type("normal").build());

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.HALTED);
    assertThat(metaData.getOrderRestriction()).isNull();
    assertThat(metaData.isTradable()).isFalse();
  }

  @Test
  void currencyPairToInstrumentMetaData_unknownTradeStatus() {
    InstrumentMetaData metaData =
        GateioAdapters.currencyPairToInstrumentMetaData(
            GateioCurrencyPairDetails.builder().build());

    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.UNKNOWN);
    assertThat(metaData.getStatusRaw()).isNull();
    assertThat(metaData.isTradable()).isFalse();
  }
}
