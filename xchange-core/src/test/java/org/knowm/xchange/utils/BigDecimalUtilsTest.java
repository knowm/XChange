package org.knowm.xchange.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

class BigDecimalUtilsTest {

  @Test
  void roundToStepSize() {
    BigDecimal result =
        BigDecimalUtils.roundToStepSize(new BigDecimal("3502.31111111"), new BigDecimal("0.25"));
    assertThat(result).isEqualByComparingTo("3502.25");
  }

  @Test
  void roundToStepSizeFloorWithMoreThanSixteenDigitsOfSteps() {
    // 98765432123456789 steps of 1e-9: 17 digits, more than a 64-bit decimal context keeps
    BigDecimal value = new BigDecimal("98765432.123456789");
    BigDecimal result =
        BigDecimalUtils.roundToStepSize(value, new BigDecimal("0.000000001"), RoundingMode.FLOOR);
    assertThat(result).isEqualByComparingTo("98765432.123456789");
    assertThat(result).isLessThanOrEqualTo(value);
  }

  @Test
  void roundToStepSizeFloorDropsOnlyTheRemainder() {
    BigDecimal result =
        BigDecimalUtils.roundToStepSize(
            new BigDecimal("1234567890123.4567891"),
            new BigDecimal("0.000001"),
            RoundingMode.FLOOR);
    assertThat(result).isEqualByComparingTo("1234567890123.456789");
  }

  @Test
  void roundToStepSizeCeilingWithMoreThanSixteenDigitsOfSteps() {
    BigDecimal result =
        BigDecimalUtils.roundToStepSize(
            new BigDecimal("98765432.1234567891"),
            new BigDecimal("0.000000001"),
            RoundingMode.CEILING);
    assertThat(result).isEqualByComparingTo("98765432.123456790");
  }
}
