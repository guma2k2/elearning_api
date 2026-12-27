package com.backend.elearning.common.security;

import static com.backend.elearning.common.constant.Constants.AUTH.BEARER_TOKEN;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import io.jsonwebtoken.JwtException;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/** Checks a token in the same way for HTTP requests and WebSocket connections. */
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TokenAuthenticator {

    JWTUtil jwtUtil;
    UserDetailsService userDetailsService;
    TokenSessions tokenSessions;

    public static @Nullable String bearerToken(@Nullable String authorizationHeader) {
        return authorizationHeader != null && authorizationHeader.startsWith(BEARER_TOKEN)
                ? authorizationHeader.substring(BEARER_TOKEN.length())
                : null;
    }

    /** The details of the result are the id of the login session. */
    public Authentication authenticate(String token) {
        try {
            return authenticateAccount(token);
        } catch (JwtException | IllegalArgumentException | ApplicationException ex) {
            // Raised for a malformed, expired or empty token, a user that no longer exists or is deactivated,
            // or a login that has ended.
            log.warn("Rejected token: {}", ex.getMessage());
            throw new ApplicationException(ErrorCode.INVALID_TOKEN);
        }
    }

    private Authentication authenticateAccount(String token) {
        UserDetails account = userDetailsService.loadUserByUsername(jwtUtil.getSubject(token));
        if (!account.isEnabled()) {
            throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
        }
        UUID sessionId = jwtUtil.getSessionId(token);
        if (sessionId == null
                || !tokenSessions.use(sessionId, account)
                || !jwtUtil.isTokenValid(token, account.getUsername())) {
            throw new ApplicationException(ErrorCode.INVALID_TOKEN);
        }
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities());
        authentication.setDetails(sessionId);
        return authentication;
    }
}
