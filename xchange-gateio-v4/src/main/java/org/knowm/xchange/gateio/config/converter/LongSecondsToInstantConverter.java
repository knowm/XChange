package org.knowm.xchange.gateio.config.converter;

import com.fasterxml.jackson.databind.util.StdConverter;
import java.time.Instant;

/**
 * Converts an integral timestamp in seconds to {@code Instant}. Gate reports such fields as JSON
 * numbers, e.g. the {@code launch_time} of a futures contract, so the value must not be read as
 * milliseconds. Fields whose name ends in {@code _ms} carry milliseconds and keep using {@link
 * LongToInstantConverter}.
 */
public class LongSecondsToInstantConverter extends StdConverter<Long, Instant> {

  @Override
  public Instant convert(final Long value) {
    return Instant.ofEpochSecond(value);
  }
}
