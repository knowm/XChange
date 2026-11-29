package org.knowm.xchange.binance.service;

import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.BinanceAdapters;
import org.knowm.xchange.binance.BinanceIntegrationTestParent;
import org.knowm.xchange.binance.dto.marketdata.BinanceTicker24h;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;

class BinanceMarketDataServiceIntegration extends BinanceIntegrationTestParent {

  @Test
  void valid_single_ticker() throws Exception {
    Ticker ticker = exchange.getMarketDataService().getTicker(CurrencyPair.BTC_USDT);

    assertThat(ticker.getInstrument()).isEqualTo(CurrencyPair.BTC_USDT);
    assertThat(ticker.getLast()).isNotNull();

    if (ticker.getBid().signum() > 0 && ticker.getAsk().signum() > 0) {
      assertThat(ticker.getBid()).isLessThan(ticker.getAsk());
    }
  }

  @Test
  void valid_tickers() throws Exception {
    List<Ticker> tickers = exchange.getMarketDataService().getTickers(null);
    assertThat(tickers).isNotEmpty();

    assertThat(tickers)
        .allSatisfy(
            ticker -> {
              assertThat(ticker.getInstrument()).isNotNull();
              assertThat(ticker.getLast()).isNotNull();

              if (ticker.getBid().signum() > 0 && ticker.getAsk().signum() > 0) {
                assertThat(ticker.getBid()).isLessThan(ticker.getAsk());
              }
            });
  }

  @Test
  void includes_all_trading_spot_symbols_in_tickers() throws Exception {
    BinanceMarketDataServiceRaw marketData =
        (BinanceMarketDataServiceRaw) exchange.getMarketDataService();

    Set<String> expectedSpotSymbols =
        marketData.getExchangeInfo().getSymbols().stream()
            .filter(symbol -> "TRADING".equals(symbol.getStatus()))
            .filter(symbol -> Boolean.parseBoolean(symbol.getIsSpotTradingAllowed()))
            .map(symbol -> symbol.getSymbol())
            .collect(toSet());

    Set<String> tickerSymbols =
        exchange.getMarketDataService().getTickers(null).stream()
            .map(ticker -> BinanceAdapters.toSymbol(ticker.getInstrument()))
            .collect(toSet());
    tickerSymbols.forEach(System.out::println);

    assertThat(expectedSpotSymbols).isNotEmpty();
    assertThat(tickerSymbols).containsAll(expectedSpotSymbols);
  }

  @Test
  void valid_orderbook() throws Exception {
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(CurrencyPair.BTC_USDT);

    assertThat(orderBook.getBids()).isNotEmpty();
    assertThat(orderBook.getAsks()).isNotEmpty();

    assertThat(orderBook.getAsks().get(0).getLimitPrice())
        .isGreaterThan(orderBook.getBids().get(0).getLimitPrice());

    assertThat(orderBook.getBids())
        .allSatisfy(
            limitOrder -> {
              assertThat(limitOrder.getInstrument()).isEqualTo(CurrencyPair.BTC_USDT);
              assertThat(limitOrder.getType()).isEqualTo(Order.OrderType.BID);
            });

    assertThat(orderBook.getAsks())
        .allSatisfy(
            limitOrder -> {
              assertThat(limitOrder.getInstrument()).isEqualTo(CurrencyPair.BTC_USDT);
              assertThat(limitOrder.getType()).isEqualTo(Order.OrderType.ASK);
            });
  }
}
