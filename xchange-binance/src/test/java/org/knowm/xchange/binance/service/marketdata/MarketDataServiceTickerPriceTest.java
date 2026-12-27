package org.knowm.xchange.binance.service.marketdata;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.AbstractResilienceTest;
import org.knowm.xchange.binance.BinanceAdapters;
import org.knowm.xchange.binance.dto.marketdata.BinancePrice;
import org.knowm.xchange.binance.service.BinanceMarketDataService;
import org.knowm.xchange.currency.CurrencyPair;

class MarketDataServiceTickerPriceTest extends AbstractResilienceTest {

  @Test
  void tickerPriceAsksBinanceForTheOneSymbol() throws Exception {
    BinanceAdapters.putSymbolMapping("BTCUSDT", CurrencyPair.BTC_USDT);
    // the list of all prices also holds symbols that exchangeInfo no longer lists
    stubFor(
        get(urlPathEqualTo("/api/v3/ticker/price"))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "[{\"symbol\":\"NBTUSDT\",\"price\":\"0.00000000\"},"
                            + "{\"symbol\":\"BTCUSDT\",\"price\":\"49879.48000000\"}]")));
    stubFor(
        get(urlPathEqualTo("/api/v3/ticker/price"))
            .withQueryParam("symbol", equalTo("BTCUSDT"))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"symbol\":\"BTCUSDT\",\"price\":\"49879.48000000\"}")));
    BinanceMarketDataService service =
        (BinanceMarketDataService) createExchangeWithRetryDisabled().getMarketDataService();

    BinancePrice price = service.tickerPrice(CurrencyPair.BTC_USDT);

    assertThat(price.getCurrencyPair()).isEqualTo(CurrencyPair.BTC_USDT);
    assertThat(price.getPrice()).isEqualByComparingTo("49879.48");
    verify(
        getRequestedFor(urlPathEqualTo("/api/v3/ticker/price"))
            .withQueryParam("symbol", equalTo("BTCUSDT")));
  }

  @Test
  void tickerPriceKeepsTheRequestedPairForASymbolMissingFromTheMapping() throws Exception {
    // a symbol listed after exchangeInfo was loaded has no symbol mapping yet
    stubFor(
        get(urlPathEqualTo("/api/v3/ticker/price"))
            .withQueryParam("symbol", equalTo("NEWUSDT"))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"symbol\":\"NEWUSDT\",\"price\":\"1.50000000\"}")));
    BinanceMarketDataService service =
        (BinanceMarketDataService) createExchangeWithRetryDisabled().getMarketDataService();

    BinancePrice price = service.tickerPrice(new CurrencyPair("NEW/USDT"));

    assertThat(price.getCurrencyPair()).isEqualTo(new CurrencyPair("NEW/USDT"));
    assertThat(price.getPrice()).isEqualByComparingTo("1.5");
  }
}
