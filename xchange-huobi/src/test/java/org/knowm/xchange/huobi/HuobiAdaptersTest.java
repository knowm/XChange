package org.knowm.xchange.huobi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.huobi.dto.marketdata.results.HuobiAllTickersResult;
import org.knowm.xchange.huobi.dto.marketdata.results.HuobiTickerResult;

class HuobiAdaptersTest {

  private final ObjectMapper mapper =
      new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  @Test
  void tickerHasTheVolumesReportedByHuobi() throws IOException {
    HuobiTickerResult result = read("example-ticker-data.json", HuobiTickerResult.class);

    Ticker ticker = HuobiAdapters.adaptTicker(result.getResult(), CurrencyPair.BTC_USDT);

    assertThat(ticker.getVolume()).isEqualByComparingTo("9475.108388385344151058");
    assertThat(ticker.getQuoteVolume()).isEqualByComparingTo("90090730.70713352507746443484");
  }

  @Test
  void allTickersHaveTheVolumesReportedByHuobi() throws IOException {
    HuobiAllTickersResult result =
        read("example-all-tickers-data.json", HuobiAllTickersResult.class);

    List<Ticker> tickers = HuobiAdapters.adaptAllTickers(result.getResult());

    assertThat(tickers).hasSize(1);
    assertThat(tickers.get(0).getInstrument()).isEqualTo(CurrencyPair.ETH_BTC);
    assertThat(tickers.get(0).getVolume()).isEqualByComparingTo("1.0206");
    assertThat(tickers.get(0).getQuoteVolume()).isEqualByComparingTo("0.0331655078");
  }

  @Test
  void allTickersLeaveOutSymbolsThatAreNotListed() throws IOException {
    HuobiAllTickersResult result =
        read("example-all-tickers-unlisted-data.json", HuobiAllTickersResult.class);

    List<Ticker> tickers = HuobiAdapters.adaptAllTickers(result.getResult());

    assertThat(tickers).extracting(Ticker::getInstrument).containsExactly(CurrencyPair.ETH_BTC);
  }

  private <T> T read(String file, Class<T> type) throws IOException {
    try (InputStream in = getClass().getResourceAsStream("/marketdata/" + file)) {
      return mapper.readValue(in, type);
    }
  }
}
