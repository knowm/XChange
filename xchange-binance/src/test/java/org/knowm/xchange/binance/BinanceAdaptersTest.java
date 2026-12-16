package org.knowm.xchange.binance;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.dto.account.AssetDetail;
import org.knowm.xchange.binance.dto.account.AssetDividendResponse;
import org.knowm.xchange.binance.dto.marketdata.BinanceAggTrades;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.BinanceExchangeInfo;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.Filter;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.Symbol;
import org.knowm.xchange.binance.dto.trade.BinanceOrder;
import org.knowm.xchange.binance.service.BinanceTradeService.BinanceOrderFlags;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.utils.ObjectMapperHelper;

class BinanceAdaptersTest {

  @Test
  void filledMarketOrder() throws Exception {

    BinanceOrder binanceOrder =
        ObjectMapperHelper.readValue(
            BinanceAdaptersTest.class.getResource(
                "/org/knowm/xchange/binance/filled-market-order.json"),
            BinanceOrder.class);
    Order order = BinanceAdapters.adaptOrder(binanceOrder, false);
    assertThat(order).isInstanceOf(MarketOrder.class);
    MarketOrder marketOrder = (MarketOrder) order;
    assertThat(marketOrder.getStatus()).isEqualByComparingTo(Order.OrderStatus.FILLED);
    assertThat(marketOrder.getOriginalAmount()).isEqualByComparingTo("0.10700000");
    assertThat(marketOrder.getCumulativeAmount()).isEqualByComparingTo("0.10700000");
    assertThat(marketOrder.getRemainingAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(marketOrder.getAveragePrice()).isEqualByComparingTo("0.01858383");
    assertThat(marketOrder.getOrderFlags())
        .contains(BinanceOrderFlags.withClientId("gzcLIkn86ag3FycOCEl6Vi"));

    MarketOrder copy = ObjectMapperHelper.viaJSON(marketOrder);
    assertThat(copy).usingRecursiveComparison().isEqualTo(marketOrder);
  }

  @Test
  void filledFuturesMarketOrderWithoutCumulativeQuoteQty() throws Exception {

    // USDT-M futures order responses carry "cumQuote" instead of "cummulativeQuoteQty"; adapting
    // such an order must not throw (regression test for #5074)
    BinanceOrder binanceOrder =
        ObjectMapperHelper.readValue(
            BinanceAdaptersTest.class.getResource(
                "/org/knowm/xchange/binance/filled-futures-market-order.json"),
            BinanceOrder.class);
    assertThat(binanceOrder.cumulativeQuoteQty).isNull();

    Order order = BinanceAdapters.adaptOrder(binanceOrder, true);
    assertThat(order).isInstanceOf(MarketOrder.class);
    assertThat(order.getStatus()).isEqualByComparingTo(Order.OrderStatus.FILLED);
    assertThat(order.getOriginalAmount()).isEqualByComparingTo("0.5");
    assertThat(order.getCumulativeAmount()).isEqualByComparingTo("0.5");
    assertThat(order.getAveragePrice()).isEqualByComparingTo("64250.1");
  }

  @Test
  void assetDividendList() throws Exception {

    AssetDividendResponse assetDividendList =
        ObjectMapperHelper.readValue(
            BinanceAdaptersTest.class.getResource(
                "/org/knowm/xchange/binance/asset-dividend-list.json"),
            AssetDividendResponse.class);

    assertThat(assetDividendList.getTotal()).isEqualByComparingTo(BigDecimal.ONE);

    AssetDividendResponse.AssetDividend assetDividend = assetDividendList.getData().get(0);
    assertThat(assetDividend.getAmount()).isEqualByComparingTo(BigDecimal.valueOf(10L));
    assertThat(assetDividend.getAsset()).isEqualTo("BHFT");
    assertThat(assetDividend.getDivTime()).isEqualByComparingTo(1563189166000L);
    assertThat(assetDividend.getEnInfo()).isEqualTo("BHFT distribution");
    assertThat(assetDividend.getTranId()).isEqualByComparingTo(2968885920L);
  }

  // Tests that the conversion from Date/time String to Date is done for time zone UTC
  // regardless of the time zone of the system
  @Test
  void toDate() {
    String applyTimeUTC = "2018-10-09 07:56:10";
    assertThat(BinanceAdapters.toDate(applyTimeUTC).getTime()).isEqualByComparingTo(1539071770000L);
  }

  @Test
  void adaptFutureExchangeMetaDataStatusAndDates() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT_250228");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setStatus("SETTLING");
    symbol.setContractType("PERPETUAL");
    symbol.setOnboardDate(1596744800000L);
    symbol.setDeliveryDate(1738306800000L);
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument instrument = new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP");
    InstrumentMetaData instrumentMetaData = metaData.getInstruments().get(instrument);
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(instrumentMetaData.getListingDate()).isEqualTo(Instant.ofEpochMilli(1596744800000L));
    assertThat(instrumentMetaData.getDelistingDate())
        .isEqualTo(Instant.ofEpochMilli(1738306800000L));
    assertThat(instrumentMetaData.getExpirationDate()).isNull();
  }

  @Test
  void adaptFutureExchangeMetaDataPerpetualDeliveryDateSentinel() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setStatus("TRADING");
    symbol.setContractType("PERPETUAL");
    symbol.setOnboardDate(1596744800000L);
    symbol.setDeliveryDate(4133404800000L); // Binance "no delivery date" sentinel
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument instrument = new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP");
    InstrumentMetaData instrumentMetaData = metaData.getInstruments().get(instrument);
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(instrumentMetaData.getExpirationDate()).isNull();
    assertThat(instrumentMetaData.getDelistingDate()).isNull();
  }

  @Test
  void adaptExchangeMetaDataCancelOnlyIsDelisting() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setStatus("CANCEL_ONLY");
    symbol.setBaseAssetPrecision("8");
    symbol.setQuotePrecision("8");
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        BinanceAdapters.adaptExchangeMetaData(
            exchangeInfo, Collections.<String, AssetDetail>emptyMap());

    InstrumentMetaData instrumentMetaData =
        metaData.getInstruments().get(new CurrencyPair("BTC/USDT"));
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(instrumentMetaData.getListingDate()).isNull();
    assertThat(instrumentMetaData.getDelistingDate()).isNull();
    assertThat(instrumentMetaData.getExpirationDate()).isNull();
  }

  @Test
  void adaptFutureExchangeMetaDataZeroOnboardDate() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT_250228");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setStatus("TRADING");
    symbol.setContractType("PERPETUAL");
    symbol.setOnboardDate(0L); // old futures symbols report no onboard date
    symbol.setDeliveryDate(1738306800000L);
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument instrument = new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP");
    InstrumentMetaData instrumentMetaData = metaData.getInstruments().get(instrument);
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getListingDate()).isNull();
    assertThat(instrumentMetaData.getDelistingDate()).isNull();
    assertThat(instrumentMetaData.getExpirationDate())
        .isEqualTo(Instant.ofEpochMilli(1738306800000L));
  }

  @Test
  void mapBinanceStatusCoversWholeTable() {
    assertThat(BinanceAdapters.mapBinanceStatus("TRADING")).isEqualTo(InstrumentStatus.TRADING);
    assertThat(BinanceAdapters.mapBinanceStatus("CANCEL_ONLY"))
        .isEqualTo(InstrumentStatus.DELISTING);
    assertThat(BinanceAdapters.mapBinanceStatus("HALT")).isEqualTo(InstrumentStatus.HALTED);
    assertThat(BinanceAdapters.mapBinanceStatus("END_OF_DAY")).isEqualTo(InstrumentStatus.HALTED);
    assertThat(BinanceAdapters.mapBinanceStatus("BREAK")).isEqualTo(InstrumentStatus.HALTED);
    assertThat(BinanceAdapters.mapBinanceStatus("PRE_TRADING"))
        .isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(BinanceAdapters.mapBinanceStatus("POST_TRADING")).isEqualTo(InstrumentStatus.HALTED);
    assertThat(BinanceAdapters.mapBinanceStatus("AUCTION_MATCH"))
        .isEqualTo(InstrumentStatus.HALTED);
    assertThat(BinanceAdapters.mapBinanceStatus("PENDING_TRADING"))
        .isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(BinanceAdapters.mapBinanceStatus("SETTLING")).isEqualTo(InstrumentStatus.DELISTING);
    assertThat(BinanceAdapters.mapBinanceStatus("PRE_SETTLE"))
        .isEqualTo(InstrumentStatus.DELISTING);
    assertThat(BinanceAdapters.mapBinanceStatus("PRE_DELIVERING"))
        .isEqualTo(InstrumentStatus.EXPIRED);
    assertThat(BinanceAdapters.mapBinanceStatus("DELIVERING")).isEqualTo(InstrumentStatus.EXPIRED);
    assertThat(BinanceAdapters.mapBinanceStatus("DELIVERED")).isEqualTo(InstrumentStatus.EXPIRED);
    assertThat(BinanceAdapters.mapBinanceStatus("CLOSE")).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(BinanceAdapters.mapBinanceStatus("SOMETHING_NEW"))
        .isEqualTo(InstrumentStatus.UNKNOWN);
    assertThat(BinanceAdapters.mapBinanceStatus(null)).isNull();
  }

  @Test
  void adaptExchangeMetaDataIncludesBreakSymbolAsHalted() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("NEOBTC");
    symbol.setBaseAsset("NEO");
    symbol.setQuoteAsset("BTC");
    symbol.setStatus("BREAK");
    symbol.setBaseAssetPrecision("8");
    symbol.setQuotePrecision("8");
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    Filter lotSize = new Filter();
    lotSize.setFilterType("LOT_SIZE");
    lotSize.setMinQty("0.01000000");
    lotSize.setMaxQty("100.00000000");
    lotSize.setStepSize("0.01000000");
    Filter priceFilter = new Filter();
    priceFilter.setFilterType("PRICE_FILTER");
    priceFilter.setTickSize("0.00000100");
    priceFilter.setMaxPrice("1000.00000000");
    symbol.setFilters(new Filter[] {lotSize, priceFilter});

    ExchangeMetaData metaData =
        BinanceAdapters.adaptExchangeMetaData(
            BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build(),
            Collections.<String, AssetDetail>emptyMap());

    InstrumentMetaData instrumentMetaData =
        metaData.getInstruments().get(new CurrencyPair("NEO/BTC"));
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isEqualTo(InstrumentStatus.HALTED);
    assertThat(instrumentMetaData.getMinimumAmount()).isEqualByComparingTo("0.01");
    assertThat(instrumentMetaData.getMaximumAmount()).isEqualByComparingTo("100");
    assertThat(instrumentMetaData.getAmountStepSize()).isEqualByComparingTo("0.01");
    assertThat(instrumentMetaData.getPriceStepSize()).isEqualByComparingTo("0.000001");
    assertThat(metaData.getCurrencies()).containsKeys(Currency.NEO, Currency.BTC);
  }

  @Test
  void adaptExchangeMetaDataSkipsSymbolsWithoutRequiredFields() {

    Symbol valid = new Symbol();
    valid.setSymbol("BTCUSDT");
    valid.setBaseAsset("BTC");
    valid.setQuoteAsset("USDT");
    valid.setStatus("TRADING");
    valid.setBaseAssetPrecision("8");
    valid.setQuotePrecision("8");
    valid.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    valid.setFilters(new Filter[0]);

    Symbol withoutBaseAsset = new Symbol();
    withoutBaseAsset.setSymbol("BNBUSDT");
    withoutBaseAsset.setQuoteAsset("BNB");
    withoutBaseAsset.setStatus("TRADING");
    withoutBaseAsset.setBaseAssetPrecision("8");
    withoutBaseAsset.setQuotePrecision("8");
    withoutBaseAsset.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    withoutBaseAsset.setFilters(new Filter[0]);

    Symbol withoutQuotePrecision = new Symbol();
    withoutQuotePrecision.setSymbol("ETHLTC");
    withoutQuotePrecision.setBaseAsset("ETH");
    withoutQuotePrecision.setQuoteAsset("LTC");
    withoutQuotePrecision.setStatus("TRADING");
    withoutQuotePrecision.setBaseAssetPrecision("8");
    withoutQuotePrecision.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    withoutQuotePrecision.setFilters(new Filter[0]);

    ExchangeMetaData metaData =
        BinanceAdapters.adaptExchangeMetaData(
            BinanceExchangeInfo.builder()
                .symbols(Arrays.asList(valid, withoutBaseAsset, withoutQuotePrecision))
                .build(),
            Collections.<String, AssetDetail>emptyMap());

    assertThat(metaData.getInstruments()).containsOnlyKeys(new CurrencyPair("BTC/USDT"));
    assertThat(metaData.getCurrencies()).containsOnlyKeys(Currency.BTC, Currency.USDT);
  }

  @Test
  void adaptExchangeMetaDataSkipsSymbolsWithoutFiltersOrOrderTypes() {

    Symbol valid = new Symbol();
    valid.setSymbol("BTCUSDT");
    valid.setBaseAsset("BTC");
    valid.setQuoteAsset("USDT");
    valid.setStatus("TRADING");
    valid.setBaseAssetPrecision("8");
    valid.setQuotePrecision("8");
    valid.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    valid.setFilters(new Filter[0]);

    Symbol withoutFilters = new Symbol();
    withoutFilters.setSymbol("ETHUSDT");
    withoutFilters.setBaseAsset("ETH");
    withoutFilters.setQuoteAsset("USDT");
    withoutFilters.setStatus("TRADING");
    withoutFilters.setBaseAssetPrecision("8");
    withoutFilters.setQuotePrecision("8");
    withoutFilters.setOrderTypes(new String[] {"LIMIT", "MARKET"});

    Symbol withoutOrderTypes = new Symbol();
    withoutOrderTypes.setSymbol("LTCUSDT");
    withoutOrderTypes.setBaseAsset("LTC");
    withoutOrderTypes.setQuoteAsset("USDT");
    withoutOrderTypes.setStatus("TRADING");
    withoutOrderTypes.setBaseAssetPrecision("8");
    withoutOrderTypes.setQuotePrecision("8");
    withoutOrderTypes.setFilters(new Filter[0]);

    ExchangeMetaData metaData =
        BinanceAdapters.adaptExchangeMetaData(
            BinanceExchangeInfo.builder()
                .symbols(Arrays.asList(valid, withoutFilters, withoutOrderTypes))
                .build(),
            Collections.<String, AssetDetail>emptyMap());

    assertThat(metaData.getInstruments()).containsOnlyKeys(new CurrencyPair("BTC/USDT"));
    assertThat(metaData.getCurrencies()).containsOnlyKeys(Currency.BTC, Currency.USDT);
  }

  @Test
  void adaptExchangeMetaDataKeepsSymbolWithoutStatus() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setBaseAssetPrecision("8");
    symbol.setQuotePrecision("8");
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    ExchangeMetaData metaData =
        BinanceAdapters.adaptExchangeMetaData(
            BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build(),
            Collections.<String, AssetDetail>emptyMap());

    InstrumentMetaData instrumentMetaData =
        metaData.getInstruments().get(new CurrencyPair("BTC/USDT"));
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isNull();
  }

  @Test
  void adaptFutureExchangeMetaDataSkipsSymbolWithoutIdentityOrFilters() {

    Symbol valid = new Symbol();
    valid.setSymbol("BTCUSDT");
    valid.setBaseAsset("BTC");
    valid.setQuoteAsset("USDT");
    valid.setStatus("TRADING");
    valid.setContractType("PERPETUAL");
    valid.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    valid.setFilters(new Filter[0]);

    Symbol withoutBaseAsset = new Symbol();
    withoutBaseAsset.setSymbol("ETHUSDT");
    withoutBaseAsset.setQuoteAsset("USDT");
    withoutBaseAsset.setStatus("TRADING");
    withoutBaseAsset.setContractType("PERPETUAL");
    withoutBaseAsset.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    withoutBaseAsset.setFilters(new Filter[0]);

    Symbol withoutFilters = new Symbol();
    withoutFilters.setSymbol("LTCUSDT");
    withoutFilters.setBaseAsset("LTC");
    withoutFilters.setQuoteAsset("USDT");
    withoutFilters.setStatus("TRADING");
    withoutFilters.setContractType("PERPETUAL");
    withoutFilters.setOrderTypes(new String[] {"LIMIT", "MARKET"});

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder()
            .symbols(Arrays.asList(valid, withoutBaseAsset, withoutFilters))
            .build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    assertThat(metaData.getInstruments())
        .containsOnlyKeys(new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP"));
  }

  @Test
  void adaptFutureExchangeMetaDataIncludesClosedSymbol() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSDT");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USDT");
    symbol.setStatus("CLOSE");
    symbol.setContractType("PERPETUAL");
    symbol.setOnboardDate(1596744800000L);
    symbol.setDeliveryDate(1738306800000L);
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument instrument = new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP");
    InstrumentMetaData instrumentMetaData = metaData.getInstruments().get(instrument);
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
    assertThat(instrumentMetaData.getDelistingDate())
        .isEqualTo(Instant.ofEpochMilli(1738306800000L));
    assertThat(instrumentMetaData.getExpirationDate()).isNull();
  }

  @Test
  void adaptFutureExchangeMetaDataExcludesOtherContractTypes() {

    Symbol perpetual = new Symbol();
    perpetual.setSymbol("BTCUSDT");
    perpetual.setBaseAsset("BTC");
    perpetual.setQuoteAsset("USDT");
    perpetual.setStatus("TRADING");
    perpetual.setContractType("PERPETUAL");
    perpetual.setOnboardDate(1596744800000L);
    perpetual.setDeliveryDate(4133404800000L);
    perpetual.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    perpetual.setFilters(new Filter[0]);

    Symbol perpetualDelivering = new Symbol();
    perpetualDelivering.setSymbol("ETHUSDT");
    perpetualDelivering.setBaseAsset("ETH");
    perpetualDelivering.setQuoteAsset("USDT");
    perpetualDelivering.setStatus("SETTLING");
    perpetualDelivering.setContractType("PERPETUAL_DELIVERING");
    perpetualDelivering.setOnboardDate(1596744800000L);
    perpetualDelivering.setDeliveryDate(1738306800000L);
    perpetualDelivering.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    perpetualDelivering.setFilters(new Filter[0]);

    Symbol tradfi = new Symbol();
    tradfi.setSymbol("XAUUSDT");
    tradfi.setBaseAsset("XAU");
    tradfi.setQuoteAsset("USDT");
    tradfi.setStatus("TRADING");
    tradfi.setContractType("TRADIFI_PERPETUAL");
    tradfi.setOnboardDate(1596744800000L);
    tradfi.setDeliveryDate(4133404800000L);
    tradfi.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    tradfi.setFilters(new Filter[0]);

    Symbol monthly = new Symbol();
    monthly.setSymbol("BTCUSD_260130");
    monthly.setBaseAsset("BTC");
    monthly.setQuoteAsset("USD");
    monthly.setStatus("TRADING");
    monthly.setContractType("CURRENT_MONTH");
    monthly.setOnboardDate(1596744800000L);
    monthly.setDeliveryDate(1769731200000L);
    monthly.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    monthly.setFilters(new Filter[0]);

    Symbol nextMonth = new Symbol();
    nextMonth.setSymbol("BTCUSD_260227");
    nextMonth.setBaseAsset("BTC");
    nextMonth.setQuoteAsset("USD");
    nextMonth.setStatus("TRADING");
    nextMonth.setContractType("NEXT_MONTH");
    nextMonth.setOnboardDate(1596744800000L);
    nextMonth.setDeliveryDate(1772150400000L);
    nextMonth.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    nextMonth.setFilters(new Filter[0]);

    Symbol quarterly = new Symbol();
    quarterly.setSymbol("BTCUSDT_261225");
    quarterly.setBaseAsset("BTC");
    quarterly.setQuoteAsset("USDT");
    quarterly.setStatus("CLOSE");
    quarterly.setContractType("CURRENT_QUARTER");
    quarterly.setOnboardDate(1596744800000L);
    quarterly.setDeliveryDate(1798185600000L);
    quarterly.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    quarterly.setFilters(new Filter[0]);

    Symbol nextQuarter = new Symbol();
    nextQuarter.setSymbol("BTCUSDT_270326");
    nextQuarter.setBaseAsset("BTC");
    nextQuarter.setQuoteAsset("USDT");
    nextQuarter.setStatus("TRADING");
    nextQuarter.setContractType("NEXT_QUARTER");
    nextQuarter.setOnboardDate(1596744800000L);
    nextQuarter.setDeliveryDate(1806019200000L);
    nextQuarter.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    nextQuarter.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder()
            .symbols(
                Arrays.asList(
                    perpetual,
                    perpetualDelivering,
                    tradfi,
                    monthly,
                    nextMonth,
                    quarterly,
                    nextQuarter))
            .build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument btcPerp = new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP");
    Instrument ethPerp = new FuturesContract(new CurrencyPair("ETH/USDT"), "PERP");
    assertThat(metaData.getInstruments()).containsOnlyKeys(btcPerp, ethPerp);
    assertThat(metaData.getInstruments().get(btcPerp).getStatus())
        .isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getInstruments().get(btcPerp).getExpirationDate()).isNull();
    assertThat(metaData.getInstruments().get(ethPerp).getStatus())
        .isEqualTo(InstrumentStatus.DELISTING);
    assertThat(metaData.getCurrencies()).isEmpty();
  }

  @Test
  void adaptFutureExchangeMetaDataKeepsSymbolWithoutStatus() {

    Symbol symbol = new Symbol();
    symbol.setSymbol("BTCUSD_PERP");
    symbol.setBaseAsset("BTC");
    symbol.setQuoteAsset("USD");
    symbol.setContractType("PERPETUAL");
    symbol.setOnboardDate(1596744800000L);
    symbol.setDeliveryDate(4133404800000L);
    symbol.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    symbol.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder().symbols(Collections.singletonList(symbol)).build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    Instrument instrument = new FuturesContract(new CurrencyPair("BTC/USD"), "PERP");
    InstrumentMetaData instrumentMetaData = metaData.getInstruments().get(instrument);
    assertThat(instrumentMetaData).isNotNull();
    assertThat(instrumentMetaData.getStatus()).isNull();
  }

  @Test
  void adaptFutureExchangeMetaDataSkipsSymbolWithMissingOrEmptyContractType() {

    Symbol valid = new Symbol();
    valid.setSymbol("BTCUSDT");
    valid.setBaseAsset("BTC");
    valid.setQuoteAsset("USDT");
    valid.setStatus("TRADING");
    valid.setContractType("PERPETUAL");
    valid.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    valid.setFilters(new Filter[0]);

    Symbol withoutContractType = new Symbol();
    withoutContractType.setSymbol("ETHUSDT");
    withoutContractType.setBaseAsset("ETH");
    withoutContractType.setQuoteAsset("USDT");
    withoutContractType.setStatus("TRADING");
    withoutContractType.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    withoutContractType.setFilters(new Filter[0]);

    Symbol emptyContractType = new Symbol();
    emptyContractType.setSymbol("LTCUSDT");
    emptyContractType.setBaseAsset("LTC");
    emptyContractType.setQuoteAsset("USDT");
    emptyContractType.setStatus("TRADING");
    emptyContractType.setContractType("");
    emptyContractType.setOrderTypes(new String[] {"LIMIT", "MARKET"});
    emptyContractType.setFilters(new Filter[0]);

    BinanceExchangeInfo exchangeInfo =
        BinanceExchangeInfo.builder()
            .symbols(Arrays.asList(valid, withoutContractType, emptyContractType))
            .build();
    ExchangeMetaData metaData =
        new ExchangeMetaData(new HashMap<>(), new HashMap<>(), null, null, true);
    BinanceAdapters.adaptFutureExchangeMetaData(metaData, exchangeInfo);

    assertThat(metaData.getInstruments())
        .containsOnlyKeys(new FuturesContract(new CurrencyPair("BTC/USDT"), "PERP"));
  }

  // Binance reports "m": true when the buyer was the maker, i.e. the taker (aggressor) sold. Public
  // trades are reported from the taker's side, so that must be an ASK, and "m": false a BID.
  @Test
  void aggTradesAreReportedFromTheTakerSide() throws Exception {
    BinanceAggTrades[] aggTrades =
        ObjectMapperHelper.readValue(
            BinanceAdaptersTest.class.getResource("/org/knowm/xchange/binance/agg-trades.json"),
            BinanceAggTrades[].class);

    Trades trades = BinanceAdapters.adaptTrades(Arrays.asList(aggTrades), CurrencyPair.BTC_USDT);

    assertThat(trades.getTrades()).hasSize(2);
    Trade buyerWasMaker = trades.getTrades().get(0);
    assertThat(buyerWasMaker.getId()).isEqualTo("26129");
    assertThat(buyerWasMaker.getType()).isEqualTo(Order.OrderType.ASK);
    Trade buyerWasTaker = trades.getTrades().get(1);
    assertThat(buyerWasTaker.getId()).isEqualTo("26130");
    assertThat(buyerWasTaker.getType()).isEqualTo(Order.OrderType.BID);
  }

  @Test
  void convertTakerSide() {
    assertThat(BinanceAdapters.convertTakerSide(true)).isEqualTo(Order.OrderType.ASK);
    assertThat(BinanceAdapters.convertTakerSide(false)).isEqualTo(Order.OrderType.BID);
  }
}
