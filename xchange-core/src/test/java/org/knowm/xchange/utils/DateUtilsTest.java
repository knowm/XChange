package org.knowm.xchange.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

public class DateUtilsTest {

  private final DateFormat isoDateFormat;
  private final DateFormat rfc3339DateFormat;

  public DateUtilsTest() {
    TimeZone tz = TimeZone.getTimeZone("UTC");
    isoDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS");
    isoDateFormat.setTimeZone(tz);

    rfc3339DateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
  }

  @Test
  void fromISODateString() throws Exception {
    String input = "2016-06-10T12:16:11.717Z";
    Date expectedOutput = isoDateFormat.parse("2016-06-10T12:16:11.717");

    assertThat(DateUtils.fromISODateString(input)).isEqualTo(expectedOutput);
  }

  @Test
  void fromISODateStringWrongTimezone() throws Exception {
    String input = "2016-06-10T12:16:11.717";

    assertThatExceptionOfType(InvalidFormatException.class)
        .isThrownBy(() -> DateUtils.fromISODateString(input));
  }

  @Test
  void toISODateStringIsUtcWhateverTheDefaultTimeZone() {
    TimeZone defaultTimeZone = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));

      assertThat(DateUtils.toISODateString(new Date(1465560971717L)))
          .isEqualTo("2016-06-10T12:16:11.717Z");
    } finally {
      TimeZone.setDefault(defaultTimeZone);
    }
  }

  @Test
  void toISODateStringRoundTripsThroughFromISODateString() throws Exception {
    TimeZone defaultTimeZone = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
      Date date = new Date(1465560971717L);

      assertThat(DateUtils.fromISODateString(DateUtils.toISODateString(date))).isEqualTo(date);
    } finally {
      TimeZone.setDefault(defaultTimeZone);
    }
  }

  @Test
  void fromRFC3339DateString() throws Exception {
    String input = "2018-01-15 12:16:11";
    Date expectedOutput = rfc3339DateFormat.parse("2018-01-15 12:16:11");

    assertThat(DateUtils.fromRfc3339DateString(input)).isEqualTo(expectedOutput);
  }
}
