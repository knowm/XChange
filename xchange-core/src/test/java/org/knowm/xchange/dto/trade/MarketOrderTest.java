package org.knowm.xchange.dto.trade;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.utils.ObjectMapperHelper;

class MarketOrderTest {
  @Test
  void builder() {
    final Order.OrderType type = Order.OrderType.BID;
    final BigDecimal originalAmount = new BigDecimal("99.401");
    final BigDecimal cumulativeAmount = new BigDecimal("44.401");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final CurrencyPair currencyPair = CurrencyPair.LTC_BTC;
    final BigDecimal fee = new BigDecimal("22.2");
    final Currency feeCurrency = Currency.USD;
    final String leverage = "5";
    final String userReference = "123";
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;

    final MarketOrder copy =
        new MarketOrder.Builder(type, currencyPair)
            .originalAmount(originalAmount)
            .averagePrice(averagePrice)
            .cumulativeAmount(cumulativeAmount)
            .orderStatus(status)
            .timestamp(timestamp)
            .id(id)
            .flag(TestFlags.TEST1)
            .fee(fee)
            .feeCurrency(feeCurrency)
            .leverage(leverage)
            .userReference(userReference)
            .build();

    assertThat(copy.getType()).isEqualTo(type);
    assertThat(copy.getOriginalAmount()).isEqualTo(originalAmount);
    assertThat(copy.getCumulativeAmount()).isEqualTo(cumulativeAmount);
    assertThat(copy.getAveragePrice()).isEqualTo(averagePrice);
    assertThat(copy.getCurrencyPair()).isEqualTo(currencyPair);
    assertThat(copy.getTimestamp()).isEqualTo(timestamp);
    assertThat(copy.getId()).isEqualTo(id);
    assertThat(copy.getOrderFlags()).hasSize(1);
    assertThat(copy.getOrderFlags()).containsExactly(TestFlags.TEST1);
    assertThat(copy.hasFlag(TestFlags.TEST1)).isTrue();
    assertThat(copy.getStatus()).isEqualTo(status);
    assertThat(copy.getFee()).isEqualTo(fee);
    assertThat(copy.getFeeCurrency()).isEqualTo(feeCurrency);
    assertThat(copy.getLeverage()).isEqualTo(leverage);
    assertThat(copy.getUserReference()).isEqualTo(userReference);
  }

  @Test
  void builderFrom() throws Exception {
    final Order.OrderType type = Order.OrderType.ASK;
    final BigDecimal originalAmount = new BigDecimal("100.501");
    final BigDecimal cumulativeAmount = new BigDecimal("44.401");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final CurrencyPair currencyPair = CurrencyPair.BTC_USD;
    final BigDecimal fee = new BigDecimal("22.2");
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;

    final MarketOrder original =
        new MarketOrder(
            type,
            originalAmount,
            currencyPair,
            id,
            timestamp,
            averagePrice,
            cumulativeAmount,
            fee,
            status);
    original.addOrderFlag(TestFlags.TEST1);
    original.addOrderFlag(TestFlags.TEST3);
    original.setFeeCurrency(Currency.USD);
    original.setLeverage("10");
    final MarketOrder copy = MarketOrder.Builder.from(original).build();

    assertThat(copy).isEqualToComparingFieldByField(original);
  }

  @Test
  void serializeDeserialize() throws Exception {
    final Order.OrderType type = Order.OrderType.ASK;
    final BigDecimal originalAmount = new BigDecimal("100.501");
    final BigDecimal cumulativeAmount = new BigDecimal("44.401");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final CurrencyPair currencyPair = CurrencyPair.BTC_USD;
    final BigDecimal fee = new BigDecimal("22.2");
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;

    final MarketOrder original =
        new MarketOrder(
            type,
            originalAmount,
            currencyPair,
            id,
            timestamp,
            averagePrice,
            cumulativeAmount,
            fee,
            status);
    original.addOrderFlag(TestFlags.TEST1);
    original.addOrderFlag(TestFlags.TEST3);
    original.setFeeCurrency(Currency.USD);
    original.setLeverage("10");

    MarketOrder jsonCopy = ObjectMapperHelper.viaJSON(original);
    assertThat(jsonCopy).isEqualToComparingFieldByField(original);
  }

  private enum TestFlags implements Order.IOrderFlags {
    TEST1,
    TEST2,
    TEST3
  }
}
