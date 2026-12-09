package org.knowm.xchange.binance;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.dto.account.AssetDividendResponse;
import org.knowm.xchange.binance.dto.marketdata.BinanceAggTrades;
import org.knowm.xchange.binance.dto.trade.BinanceOrder;
import org.knowm.xchange.binance.service.BinanceTradeService.BinanceOrderFlags;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.dto.trade.MarketOrder;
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
