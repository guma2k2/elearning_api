package com.backend.elearning.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LocalTimesTest {

    @ParameterizedTest
    @ValueSource(strings = {"2027-02-01T00:00:00", "2027-02-01T00:00"})
    void secondsCanBeLeftOut(String text) {
        assertThat(LocalTimes.parse(text)).isEqualTo(LocalDateTime.of(2027, 2, 1, 0, 0));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2027-01-10T12:00:00Z",
                "2027-01-10T12:00:00+07:00",
                "2027-02-31T00:00:00",
                "2027-02-29T00:00:00",
                "2027-01-10 12:00:00",
                "2027-01-10T12:00:00.5",
                "2027-01-10T24:00:00",
                "+12027-01-10T12:00:00",
                "2027-01-10",
                "1799550000",
                ""
            })
    void otherFormatsAreRefused(String text) {
        assertThatThrownBy(() -> LocalTimes.parse(text)).isInstanceOf(DateTimeException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "2027-02-01T00:00:00, Asia/Ho_Chi_Minh, 2027-01-31T17:00:00Z",
        "2027-02-01T00:00:00, Asia/Saigon, 2027-01-31T17:00:00Z",
        "2027-02-01T00:00:00, UTC, 2027-02-01T00:00:00Z",
        // Skipped when clocks go forward.
        "2027-03-14T02:30:00, America/New_York, 2027-03-14T07:30:00Z",
        // Happens twice when clocks go back.
        "2027-11-07T01:30:00, America/New_York, 2027-11-07T05:30:00Z"
    })
    void localTimeIsReadInTheTimeZone(String text, String zone, String expected) {
        assertThat(LocalTimes.toInstant(LocalTimes.parse(text), ZoneId.of(zone)))
                .isEqualTo(Instant.parse(expected));
    }
}
