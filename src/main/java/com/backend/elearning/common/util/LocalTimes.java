package com.backend.elearning.common.util;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Times that people enter, without a time zone, such as {@code 2027-02-01T00:00:00}. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LocalTimes {

    // Strict, so 31 February is refused. Browsers leave out seconds that are zero.
    private static final DateTimeFormatter FORMAT = new DateTimeFormatterBuilder()
            .appendValue(ChronoField.YEAR, 4)
            .appendPattern("-MM-dd'T'HH:mm[:ss]")
            .toFormatter()
            .withResolverStyle(ResolverStyle.STRICT);

    public static LocalDateTime parse(String text) {
        return LocalDateTime.parse(text, FORMAT);
    }

    /**
     * Where clocks change, a skipped time moves forward by the skipped hour, and a time that happens twice means the
     * first one.
     */
    public static Instant toInstant(LocalDateTime time, ZoneId zone) {
        return ZonedDateTime.ofLocal(time, zone, null).toInstant();
    }
}
