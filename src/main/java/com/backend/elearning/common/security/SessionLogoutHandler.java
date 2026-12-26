package com.backend.elearning.common.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

/** Reads the token itself, because the logout filter runs before {@link JWTAuthenticationFilter}. */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SessionLogoutHandler implements LogoutHandler {

    JWTUtil jwtUtil;
    TokenSessions tokenSessions;

    @Override
    public void logout(
            HttpServletRequest request, HttpServletResponse response, @Nullable Authentication authentication) {
        String token = JWTAuthenticationFilter.bearerToken(request);
        if (token == null) {
            return;
        }
        try {
            UUID sessionId = jwtUtil.getSessionId(token);
            if (sessionId != null) {
                tokenSessions.end(sessionId);
            }
        } catch (JwtException | IllegalArgumentException ex) {
            // Such a token no longer works anywhere, so there is nothing to log out from.
            log.debug("Logout with an unusable token: {}", ex.getMessage());
        }
    }
}
