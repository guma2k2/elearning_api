package com.backend.elearning.identity.service;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.model.User;
import java.time.ZoneId;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** The time zones that staff users chose. An account without one counts as UTC. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffTimeZones {

    private static final ZoneId DEFAULT = ZoneId.of("UTC");

    UserRepository userRepository;

    /** Read from the database each time, so a change counts at once. */
    public ZoneId ofCaller() {
        return userRepository
                .findByEmail(SecurityUtils.currentUserEmail())
                .map(StaffTimeZones::of)
                .orElse(DEFAULT);
    }

    /** The time zone of a request, or that of the caller when the request has none. */
    public ZoneId ofRequest(@Nullable String timezone) {
        return timezone == null ? ofCaller() : ZoneId.of(timezone);
    }

    public static ZoneId of(User user) {
        return user.getTimezone() == null ? DEFAULT : ZoneId.of(user.getTimezone());
    }
}
