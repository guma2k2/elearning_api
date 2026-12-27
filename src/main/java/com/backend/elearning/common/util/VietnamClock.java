package com.backend.elearning.common.util;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** The time of coupons, promotions and payments. It does not depend on the time zone of the server. */
@Component
public class VietnamClock {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    /** In microseconds, like the database, so a saved time equals the one that was read here. */
    public LocalDateTime now() {
        return LocalDateTime.now(ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
