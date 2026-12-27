package com.backend.elearning.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.TimeZone;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VietnamClockTest {

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "Asia/Ho_Chi_Minh", "America/New_York"})
    void timeDoesNotDependOnTheServer(String serverZone) {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));

            LocalDateTime now = new VietnamClock().now();

            assertThat(Duration.between(now.toInstant(ZoneOffset.ofHours(7)), Instant.now()))
                    .isBetween(Duration.ZERO, Duration.ofMinutes(1));
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
