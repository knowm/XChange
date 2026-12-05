package org.knowm.xchange.dto.meta;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Verifies the constant sets of {@link InstrumentStatus} and {@link OrderRestriction}. */
class InstrumentStatusTest {

  @Test
  void instrumentStatusShouldContainUnknownAndHaveExactlySevenConstants() {

    assertThat(InstrumentStatus.valueOf("UNKNOWN")).isEqualTo(InstrumentStatus.UNKNOWN);
    assertThat(InstrumentStatus.values()).hasSize(7);
  }

  @Test
  void orderRestrictionShouldHaveExactlySixConstants() {

    assertThat(OrderRestriction.values()).hasSize(6);
  }
}
