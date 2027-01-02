package org.knowm.xchange.okex.service;

import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.marketdata.FundingRate;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.exceptions.NotYetImplementedForExchangeException;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.okex.OkexAdapters;
import org.knowm.xchange.okex.OkexExchange;
import org.knowm.xchange.okex.dto.OkexInstType;
import org.knowm.xchange.okex.dto.OkexResponse;
import org.knowm.xchange.okex.dto.marketdata.OkexCandleStick;
import org.knowm.xchange.okex.dto.marketdata.OkxFundingRateHistory;
import org.knowm.xchange.service.marketdata.MarketDataService;
import org.knowm.xchange.service.marketdata.params.Params;
import org.knowm.xchange.service.trade.params.CandleStickDataParams;
import org.knowm.xchange.service.trade.params.DefaultCandleStickParam;
import org.knowm.xchange.service.trade.params.DefaultCandleStickParamWithLimit;

/** Author: Max Gao (gaamox@tutanota.com) Created: 08-06-2021 */
public class OkexMarketDataService extends OkexMarketDataServiceRaw implements MarketDataService {

  public OkexMarketDataService(OkexExchange exchange, ResilienceRegistries resilienceRegistries) {
    super(exchange, resilienceRegistries);
  }

  @Override
  public OrderBook getOrderBook(Instrument instrument, Object... args) throws IOException {
    return OkexAdapters.adaptOrderBook(
        getOkexOrderbook(OkexAdapters.adaptInstrument(instrument)),
        instrument,
        exchange.getExchangeMetaData());
  }

  @Override
  public Trades getTrades(Instrument instrument, Object... args) throws IOException {
    return OkexAdapters.adaptTrades(
        getOkexTrades(OkexAdapters.adaptInstrument(instrument), 100).getData(),
        instrument,
        exchange.getExchangeMetaData());
  }

  @Override
  public Ticker getTicker(Instrument instrument, Object... args) throws IOException {
    return OkexAdapters.adaptTicker(
        getOkexTicker(OkexAdapters.adaptInstrument(instrument)).getData().get(0));
  }

  @Override
  public CandleStickData getCandleStickData(CurrencyPair currencyPair, CandleStickDataParams params)
      throws IOException {
    return getCandleStickData((Instrument) currencyPair, params);
  }

  @Override
  public CandleStickData getCandleStickData(Instrument instrument, CandleStickDataParams params)
      throws IOException {

    if (!(params instanceof DefaultCandleStickParam)) {
      throw new NotYetImplementedForExchangeException("Only DefaultCandleStickParam is supported");
    }
    DefaultCandleStickParam defaultCandleStickParam = (DefaultCandleStickParam) params;
    OkexCandleStickPeriodType periodType =
        OkexCandleStickPeriodType.getPeriodTypeFromSecs(defaultCandleStickParam.getPeriodInSecs());
    if (periodType == null) {
      throw new NotYetImplementedForExchangeException(
          "Only discrete period values are supported;"
              + Arrays.toString(OkexCandleStickPeriodType.getSupportedPeriodsInSecs()));
    }

    String limit = null;
    if (params instanceof DefaultCandleStickParamWithLimit) {
      limit = String.valueOf(((DefaultCandleStickParamWithLimit) params).getLimit());
    }

    OkexResponse<List<OkexCandleStick>> historyCandle =
        getHistoryCandle(
            OkexAdapters.adaptInstrument(instrument),
            String.valueOf(defaultCandleStickParam.getEndDate().getTime()),
            // the exchange returns the candles opened after this time, without the one opened at it
            String.valueOf(defaultCandleStickParam.getStartDate().getTime() - 1),
            periodType.getFieldValue(),
            limit);
    return OkexAdapters.adaptCandleStickData(historyCandle.getData(), instrument);
  }

  @Override
  public FundingRate getFundingRate(Instrument instrument) throws IOException {
    return OkexAdapters.adaptFundingRate(
        getOkexFundingRate(OkexAdapters.adaptInstrument(instrument)).getData());
  }

  public List<Ticker> getTickers(Params params) throws IOException {
    if (!(params instanceof OkexInstType)) {
      throw new IllegalArgumentException("Params must be instance of OkexInstType");
    }
    OkexInstType instType = (OkexInstType) params;
    return getOkexTickers(instType).getData().stream()
        .map(OkexAdapters::adaptTicker)
        .collect(Collectors.toList());
  }

  public List<OkxFundingRateHistory> getFundingRateHistory(
      Instrument instrument, Long startTime, Long endTime, Integer limit) throws IOException {
    List<OkxFundingRateHistory> result =
        getOkxFundingRateHistoryRaw(
            OkexAdapters.adaptInstrument(instrument), startTime, endTime, limit);
    // sort, oldest first
    result.sort(Comparator.comparingLong(c -> c.getFundingTime().toEpochMilli()));
    return result;
  }
}
