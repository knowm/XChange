package org.knowm.xchange.kalshi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarketsResponse;
import org.knowm.xchange.kalshi.service.KalshiMarketDataServiceRaw;

/**
 * Integration test against the public (unauthenticated) Kalshi market data API. Run with {@code
 * -DskipIntegrationTests=false}.
 */
public class KalshiMarketDataIntegration {

  @Test
  void fetchesExchangeStatusMarketsAndOrderBook() throws Exception {
    Exchange exchange = ExchangeFactory.INSTANCE.createExchange(KalshiExchange.class);
    KalshiMarketDataServiceRaw marketDataService =
        (KalshiMarketDataServiceRaw) exchange.getMarketDataService();

    assertThat(marketDataService.getKalshiExchangeStatus().getExchangeActive()).isNotNull();

    KalshiMarketsResponse markets =
        marketDataService.getKalshiMarkets(5, null, null, null, "open", null);
    assertThat(markets.getMarkets()).isNotEmpty();

    CurrencyPair instrument =
        KalshiAdapters.adaptInstrument(markets.getMarkets().get(0).getTicker());
    Ticker ticker = exchange.getMarketDataService().getTicker(instrument);
    assertThat(ticker.getInstrument()).isEqualTo(instrument);

    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(instrument);
    assertThat(orderBook).isNotNull();
  }
}
