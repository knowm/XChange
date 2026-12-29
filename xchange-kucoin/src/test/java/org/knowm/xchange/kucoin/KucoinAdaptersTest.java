package org.knowm.xchange.kucoin;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.dto.meta.CurrencyMetaData;
import org.knowm.xchange.dto.meta.WalletHealth;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.kucoin.dto.request.OrderCreateApiRequest;
import org.knowm.xchange.kucoin.dto.response.KucoinCurrencyResponseV3;
import org.knowm.xchange.kucoin.dto.response.TradeHistoryResponse;

class KucoinAdaptersTest {

  @Test
  void adapt_market_buy_order() {
    OrderCreateApiRequest expected =
        OrderCreateApiRequest.builder()
            .funds(new BigDecimal("15").toPlainString())
            .clientOid("abc")
            .side("buy")
            .symbol("BTC-USDT")
            .type("market")
            .build();

    MarketOrder marketOrder =
        new MarketOrder.Builder(OrderType.BID, CurrencyPair.BTC_USDT)
            .userReference("abc")
            .originalAmount(new BigDecimal("15"))
            .build();

    OrderCreateApiRequest actual = KucoinAdapters.adaptMarketOrder(marketOrder);

    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void adapt_market_sell_order() {
    OrderCreateApiRequest expected =
        OrderCreateApiRequest.builder()
            .size(new BigDecimal("0.002").toPlainString())
            .clientOid("abc")
            .side("sell")
            .symbol("BTC-USDT")
            .type("market")
            .build();

    MarketOrder marketOrder =
        new MarketOrder.Builder(OrderType.ASK, CurrencyPair.BTC_USDT)
            .userReference("abc")
            .originalAmount(new BigDecimal("0.002"))
            .build();

    OrderCreateApiRequest actual = KucoinAdapters.adaptMarketOrder(marketOrder);

    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void adapt_trade_timestamp_from_nanoseconds() throws Exception {
    TradeHistoryResponse response =
        new ObjectMapper()
            .readValue(
                "{\"sequence\":\"22519530412201986\",\"tradeId\":\"22519530412201986\","
                    + "\"price\":\"0.00091\",\"size\":\"5.474\",\"side\":\"sell\","
                    + "\"time\":1797974925172000000}",
                TradeHistoryResponse.class);

    Trade actual =
        KucoinAdapters.adaptTrades(CurrencyPair.LTC_BTC, Collections.singletonList(response))
            .getTrades()
            .get(0);

    assertThat(actual.getTimestamp()).isEqualTo(new Date(1797974925172L));
  }

  @Test
  void adapt_currencies_listed_under_two_codes() {
    CurrencyMetaData expected = new CurrencyMetaData(8, null, null, WalletHealth.ONLINE);

    KucoinCurrencyResponseV3 current = currency("XNO", true);
    KucoinCurrencyResponseV3 retired = currency("NANO", false);

    assertThat(KucoinAdapters.toCurrencyMetaData(Arrays.asList(current, retired)))
        .hasSize(1)
        .extractingByKey(Currency.XNO)
        .usingRecursiveComparison()
        .isEqualTo(expected);
    assertThat(KucoinAdapters.toCurrencyMetaData(Arrays.asList(retired, current)))
        .hasSize(1)
        .extractingByKey(Currency.XNO)
        .usingRecursiveComparison()
        .isEqualTo(expected);
  }

  private static KucoinCurrencyResponseV3 currency(String code, boolean enabled) {
    return KucoinCurrencyResponseV3.builder()
        .currency(Currency.getInstance(code))
        .precision(8)
        .chains(
            Collections.singletonList(
                KucoinCurrencyResponseV3.Chain.builder()
                    .isDepositEnabled(enabled)
                    .isWithdrawEnabled(enabled)
                    .build()))
        .build();
  }
}
