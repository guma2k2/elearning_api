package com.backend.elearning.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UtcClockTest {

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "Asia/Ho_Chi_Minh", "America/New_York"})
    void timeDoesNotDependOnTheServer(String serverZone) {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));

            assertThat(new UtcClock().now())
                    .isBetween(Instant.now().minusSeconds(60), Instant.now().plusSeconds(1));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void timeHasNoMoreThanMicroseconds() {
        assertThat(UtcClock.read().getNano() % 1_000).isZero();
    }
}
