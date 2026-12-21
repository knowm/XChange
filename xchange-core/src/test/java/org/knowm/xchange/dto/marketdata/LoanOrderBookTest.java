package org.knowm.xchange.dto.marketdata;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.trade.FloatingRateLoanOrder;

class LoanOrderBookTest {

  private final LoanOrderBook book =
      new LoanOrderBook(
          new Date(0), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

  @Test
  void sortsFloatingRateBidsByDayPeriod() {
    FloatingRateLoanOrder longer = order(OrderType.BID, 30);
    FloatingRateLoanOrder shorter = order(OrderType.BID, 7);

    book.update(longer);
    book.update(shorter);

    assertThat(book.getFloatingRateBids()).containsExactly(shorter, longer);
  }

  @Test
  void sortsFloatingRateAsksByDayPeriod() {
    FloatingRateLoanOrder longer = order(OrderType.ASK, 30);
    FloatingRateLoanOrder shorter = order(OrderType.ASK, 7);

    book.update(longer);
    book.update(shorter);

    assertThat(book.getFloatingRateAsks()).containsExactly(shorter, longer);
  }

  private static FloatingRateLoanOrder order(OrderType type, int days) {
    return new FloatingRateLoanOrder(
        type, "USD", BigDecimal.ONE, days, String.valueOf(days), new Date(0), BigDecimal.ONE);
  }
}
