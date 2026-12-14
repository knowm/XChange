package org.knowm.xchange.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class BigDecimalUtils {

  private BigDecimalUtils() {}

  public static BigDecimal roundToStepSize(BigDecimal value, BigDecimal stepSize) {
    return roundToStepSize(value, stepSize, RoundingMode.HALF_DOWN);
  }

  /**
   * Rounds {@code value} to a whole number of {@code stepSize} steps. The division and the
   * multiplication are exact, so with {@link RoundingMode#FLOOR} the result is never greater than
   * {@code value}, however many digits the number of steps has.
   */
  public static BigDecimal roundToStepSize(
      BigDecimal value, BigDecimal stepSize, RoundingMode roundingMode) {
    BigDecimal steps = value.divide(stepSize, 0, roundingMode);
    return steps.multiply(stepSize).stripTrailingZeros();
  }
}
