package org.knowm.xchange.dto.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.utils.ObjectMapperHelper;

class BalanceTest {

  @Test
  void serializeDeserialize() throws Exception {

    Balance balance =
        new Balance.Builder()
            .available(new BigDecimal("0.12"))
            .borrowed(new BigDecimal("0.13"))
            .currency(Currency.ADA)
            .depositing(new BigDecimal("0.14"))
            .frozen(new BigDecimal("0.15"))
            .loaned(new BigDecimal("0.16"))
            .withdrawing(new BigDecimal("0.17"))
            .build();

    String json = ObjectMapperHelper.toCompactJSON(balance);

    assertThat(json).contains("\"currency\":\"ADA\"");

    Balance jsonCopy = ObjectMapperHelper.readValueStrict(json, Balance.class);
    assertThat(jsonCopy).isEqualToComparingFieldByField(balance);
  }

  @Test
  void equalsHashCodeAndCompareToIgnoreBigDecimalScale() {
    Balance a = new Balance(Currency.BTC, new BigDecimal("1.0"), new BigDecimal("1.0"));
    Balance b = new Balance(Currency.BTC, new BigDecimal("1.00"), new BigDecimal("1.00"));

    assertThat(a).isEqualTo(b);
    assertThat(a.hashCode()).isEqualTo(b.hashCode());
    assertThat(a.compareTo(b)).isZero();
    assertThat(new HashSet<>(List.of(a, b))).hasSize(1);
  }
}
