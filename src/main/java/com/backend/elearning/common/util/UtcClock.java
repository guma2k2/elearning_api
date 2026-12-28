package com.backend.elearning.common.util;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** The current time. It does not depend on the time zone of the server. */
@Component
public class UtcClock {

    public Instant now() {
        return read();
    }

    /** In microseconds, like the database, so a saved time equals the one that was read here. */
    public static Instant read() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
