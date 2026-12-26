package com.backend.elearning.identity.model;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/** Where a login comes from, as far as the request tells. */
public record ClientDevice(@Nullable String userAgent, String ipAddress) {

    public static ClientDevice from(HttpServletRequest request) {
        return new ClientDevice(request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
    }
}
