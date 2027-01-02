package org.knowm.xchange.coinbase.v2.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.coinbase.v2.dto.CoinbasePrice;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.Ticker;

class CoinbaseMarketDataServiceTest {

  @Test
  void getTickerMapsRetailSellAndBuyQuotesToBidAndAsk() throws IOException {
    CoinbaseMarketDataService service = mock(CoinbaseMarketDataService.class);
    BigDecimal sellAmount = new BigDecimal("99.25");
    BigDecimal buyAmount = new BigDecimal("101.75");
    when(service.getCoinbaseSellPrice(Currency.BTC, Currency.USD))
        .thenReturn(new CoinbasePrice(sellAmount, Currency.USD));
    when(service.getCoinbaseBuyPrice(Currency.BTC, Currency.USD))
        .thenReturn(new CoinbasePrice(buyAmount, Currency.USD));
    when(service.getTicker(CurrencyPair.BTC_USD)).thenCallRealMethod();

    Ticker ticker = assertDoesNotThrow(() -> service.getTicker(CurrencyPair.BTC_USD));

    assertEquals(CurrencyPair.BTC_USD, ticker.getInstrument());
    assertEquals(sellAmount, ticker.getBid());
    assertEquals(buyAmount, ticker.getAsk());
    assertNull(ticker.getLast());
  }
}
