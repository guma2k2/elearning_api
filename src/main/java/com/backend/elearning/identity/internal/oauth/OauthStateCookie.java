package com.backend.elearning.identity.internal.oauth;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Ties a social login to the browser that started it. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OauthStateCookie {

    public static final String NAME = "oauth2_state";

    static final Duration TIME_TO_LIVE = Duration.ofMinutes(10);

    Oauth2Properties properties;

    public ResponseCookie create(String state) {
        return build(state, TIME_TO_LIVE);
    }

    public ResponseCookie clear() {
        return build("", Duration.ZERO);
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.stateCookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
