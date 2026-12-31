package studio.film400;

import java.time.*;
import java.time.format.*;
import java.util.Locale;

final class StampDate {
  static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("yyMMdd", Locale.ROOT);

  static String date(long time) {
    return SHORT.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
  }

  // Preserve the photographer's local calendar day even when the display time zone changes.
  static String parse(String value) {
    if (value == null || value.length() < 10) return null;
    try {
      LocalDate day = LocalDate.parse(value.substring(0, 10).replace(':', '-'));
      return day.getYear() > 0 ? SHORT.format(day) : null;
    } catch (DateTimeException ignored) {
      return null;
    }
  }
}
