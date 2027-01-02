package org.knowm.xchange.dto.trade;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.utils.ObjectMapperHelper;

class StopOrderTest {
  @Test
  void builder() {
    final Order.OrderType type = Order.OrderType.BID;
    final BigDecimal originalAmount = new BigDecimal("99.401");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final BigDecimal cumulativeAmount = new BigDecimal("0.00");
    final CurrencyPair currencyPair = CurrencyPair.LTC_BTC;
    final BigDecimal limitPrice = new BigDecimal("251.64");
    final BigDecimal stopPrice = new BigDecimal("266.21");
    final BigDecimal fee = new BigDecimal("22.2");
    final Currency feeCurrency = Currency.USD;
    final String leverage = "5";
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;
    final String reference = "reference";
    final StopOrder.Intention intention = StopOrder.Intention.TAKE_PROFIT;

    final StopOrder copy =
        new StopOrder.Builder(type, currencyPair)
            .originalAmount(originalAmount)
            .averagePrice(averagePrice)
            .cumulativeAmount(cumulativeAmount)
            .limitPrice(limitPrice)
            .stopPrice(stopPrice)
            .orderStatus(status)
            .timestamp(timestamp)
            .id(id)
            .flag(TestFlags.TEST1)
            .fee(fee)
            .feeCurrency(feeCurrency)
            .leverage(leverage)
            .userReference(reference)
            .intention(intention)
            .build();

    assertThat(copy.getType()).isEqualTo(type);
    assertThat(copy.getOriginalAmount()).isEqualTo(originalAmount);
    assertThat(copy.getAveragePrice()).isEqualTo(averagePrice);
    assertThat(copy.getCumulativeAmount()).isEqualTo(cumulativeAmount);
    assertThat(copy.getCurrencyPair()).isEqualTo(currencyPair);
    assertThat(copy.getStopPrice()).isEqualTo(stopPrice);
    assertThat(copy.getLimitPrice()).isEqualTo(limitPrice);
    assertThat(copy.getTimestamp()).isEqualTo(timestamp);
    assertThat(copy.getId()).isEqualTo(id);
    assertThat(copy.getOrderFlags()).hasSize(1);
    assertThat(copy.getOrderFlags()).containsExactly(TestFlags.TEST1);
    assertThat(copy.hasFlag(TestFlags.TEST1)).isTrue();
    assertThat(copy.getStatus()).isEqualTo(status);
    assertThat(copy.getFee()).isEqualTo(fee);
    assertThat(copy.getFeeCurrency()).isEqualTo(feeCurrency);
    assertThat(copy.getLeverage()).isEqualTo(leverage);
    assertThat(copy.getUserReference()).isEqualTo(reference);
    assertThat(copy.getIntention()).isEqualTo(intention);
  }

  @Test
  void builderFrom() throws Exception {
    final Order.OrderType type = Order.OrderType.ASK;
    final BigDecimal originalAmount = new BigDecimal("100.501");
    final CurrencyPair currencyPair = CurrencyPair.BTC_USD;
    final BigDecimal limitPrice = new BigDecimal("250.34");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final BigDecimal cumulativeAmount = new BigDecimal("0.00");
    final BigDecimal stopPrice = new BigDecimal("266.21");
    final BigDecimal fee = new BigDecimal("22.2");
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;
    final String reference = "reference";
    final StopOrder.Intention intention = StopOrder.Intention.TAKE_PROFIT;
    final BigDecimal trailValue = new BigDecimal("50");

    final StopOrder original =
        new StopOrder.Builder(type, currencyPair)
            .originalAmount(originalAmount)
            .id(id)
            .timestamp(timestamp)
            .stopPrice(stopPrice)
            .limitPrice(limitPrice)
            .averagePrice(averagePrice)
            .cumulativeAmount(cumulativeAmount)
            .fee(fee)
            .feeCurrency(Currency.USD)
            .leverage("10")
            .orderStatus(status)
            .userReference(reference)
            .intention(intention)
            .trailValue(trailValue)
            .build();

    original.addOrderFlag(TestFlags.TEST1);
    original.addOrderFlag(TestFlags.TEST3);
    final StopOrder copy = StopOrder.Builder.from(original).build();

    assertThat(copy).isEqualToComparingFieldByField(original);
  }

  @Test
  void serializeDeserialize() throws Exception {
    final Order.OrderType type = Order.OrderType.ASK;
    final BigDecimal originalAmount = new BigDecimal("100.501");
    final CurrencyPair currencyPair = CurrencyPair.BTC_USD;
    final BigDecimal limitPrice = new BigDecimal("250.34");
    final BigDecimal averagePrice = new BigDecimal("255.00");
    final BigDecimal cumulativeAmount = new BigDecimal("0.00");
    final BigDecimal stopPrice = new BigDecimal("266.21");
    final BigDecimal fee = new BigDecimal("22.2");
    final Date timestamp = new Date();
    final String id = "id";
    final Order.OrderStatus status = Order.OrderStatus.FILLED;
    final String reference = "reference";
    final StopOrder.Intention intention = StopOrder.Intention.TAKE_PROFIT;
    final BigDecimal trailValue = new BigDecimal("50");

    final StopOrder original =
        new StopOrder.Builder(type, currencyPair)
            .originalAmount(originalAmount)
            .id(id)
            .timestamp(timestamp)
            .stopPrice(stopPrice)
            .limitPrice(limitPrice)
            .averagePrice(averagePrice)
            .cumulativeAmount(cumulativeAmount)
            .fee(fee)
            .feeCurrency(Currency.USD)
            .leverage("10")
            .orderStatus(status)
            .userReference(reference)
            .intention(intention)
            .trailValue(trailValue)
            .build();

    original.addOrderFlag(TestFlags.TEST1);
    original.addOrderFlag(TestFlags.TEST3);

    StopOrder jsonCopy = ObjectMapperHelper.viaJSON(original);
    assertThat(jsonCopy).isEqualToIgnoringGivenFields(original, "cumulativeAmount");
    assertThat(jsonCopy.getCumulativeAmount().compareTo(original.getCumulativeAmount()))
        .isEqualTo(0);
  }

  private enum TestFlags implements Order.IOrderFlags {
    TEST1,
    TEST2,
    TEST3
  }

  @Test
  void compareToOrdersByStopPrice() {
    StopOrder bid1 = stopOrder(Order.OrderType.BID, "1");
    StopOrder bid2 = stopOrder(Order.OrderType.BID, "2");
    StopOrder ask3 = stopOrder(Order.OrderType.ASK, "3");
    StopOrder ask4 = stopOrder(Order.OrderType.ASK, "4");

    // Sorted like LimitOrder: bid@2, bid@1, ask@3, ask@4
    assertThat(bid2.compareTo(bid1)).isEqualTo(-1);
    assertThat(bid1.compareTo(bid2)).isEqualTo(1);
    assertThat(ask3.compareTo(ask4)).isEqualTo(-1);
    assertThat(ask4.compareTo(ask3)).isEqualTo(1);
    assertThat(bid1.compareTo(stopOrder(Order.OrderType.BID, "1.0"))).isEqualTo(0);

    // Two distinct non-BID types must stay antisymmetric (the Comparable contract)
    StopOrder ask = stopOrder(Order.OrderType.ASK, "1");
    StopOrder exitAsk = stopOrder(Order.OrderType.EXIT_ASK, "1");
    assertThat(Integer.signum(ask.compareTo(exitAsk)))
        .isEqualTo(-Integer.signum(exitAsk.compareTo(ask)));
    assertThat(ask.compareTo(exitAsk)).isNotEqualTo(0);
  }

  @Test
  void sortIsIndependentOfInputOrder() {
    StopOrder bid1 = stopOrder(Order.OrderType.BID, "1");
    StopOrder bid2 = stopOrder(Order.OrderType.BID, "2");
    StopOrder bid3 = stopOrder(Order.OrderType.BID, "3");
    StopOrder ask4 = stopOrder(Order.OrderType.ASK, "4");
    StopOrder ask5 = stopOrder(Order.OrderType.ASK, "5");

    List<StopOrder> orders = new ArrayList<>(Arrays.asList(ask5, bid1, ask4, bid3, bid2));
    Collections.sort(orders);
    assertThat(orders).containsExactly(bid3, bid2, bid1, ask4, ask5);

    orders = new ArrayList<>(Arrays.asList(bid2, ask4, bid3, ask5, bid1));
    Collections.sort(orders);
    assertThat(orders).containsExactly(bid3, bid2, bid1, ask4, ask5);
  }

  private static StopOrder stopOrder(Order.OrderType type, String stopPrice) {
    return new StopOrder.Builder(type, CurrencyPair.BTC_USD)
        .originalAmount(BigDecimal.ONE)
        .stopPrice(new BigDecimal(stopPrice))
        .build();
  }
}
