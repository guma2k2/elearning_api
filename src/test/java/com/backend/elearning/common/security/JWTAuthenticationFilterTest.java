package com.backend.elearning.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.Student;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.HandlerExceptionResolver;

class JWTAuthenticationFilterTest {

    private static final String EMAIL = "someone@example.com";
    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret";
    private static final UUID SESSION_ID = UUID.randomUUID();

    private final JWTUtil jwtUtil = new JWTUtil();
    private final UserDetailsService userDetailsService = mock();
    private final TokenSessions tokenSessions = mock();
    private final HandlerExceptionResolver exceptionResolver = mock();
    private final JWTAuthenticationFilter filter =
            new JWTAuthenticationFilter(jwtUtil, userDetailsService, tokenSessions, exceptionResolver);
    private final Student account =
            Student.builder().id(1L).email(EMAIL).active(true).build();

    @BeforeEach
    void setSecret() {
        ReflectionTestUtils.setField(jwtUtil, "SECRET_KEY", SECRET);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void acceptsATokenOfAnActiveSessionAndRemembersTheSession() throws Exception {
        when(tokenSessions.use(SESSION_ID, account)).thenReturn(true);

        send(token(Instant.now().plusSeconds(60)));

        assertAccepted();
        assertThat(SecurityUtils.currentSessionId()).isEqualTo(SESSION_ID);
    }

    /** Ended, expired, unknown, or of another account. */
    @Test
    void rejectsATokenWithoutAnActiveSessionOfTheAccount() throws Exception {
        when(tokenSessions.use(SESSION_ID, account)).thenReturn(false);

        send(token(Instant.now().plusSeconds(60)));

        assertRejected();
    }

    @Test
    void rejectsATokenIssuedBeforeSessionsExisted() throws Exception {
        send(Jwts.builder()
                .subject(EMAIL)
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact());

        assertRejected();
        verifyNoInteractions(tokenSessions);
    }

    @Test
    void rejectsAnExpiredToken() throws Exception {
        send(token(Instant.now().minusSeconds(60)));

        assertRejected();
        verifyNoInteractions(tokenSessions);
    }

    @Test
    void rejectsADeactivatedAccount() throws Exception {
        account.setActive(false);

        send(token(Instant.now().plusSeconds(60)));

        assertRejected();
        verifyNoInteractions(tokenSessions);
    }

    private String token(Instant expiresAt) {
        return jwtUtil.issueToken(account, SESSION_ID, expiresAt);
    }

    private void send(String token) throws Exception {
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(account);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    private void assertAccepted() {
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo(EMAIL);
        verifyNoInteractions(exceptionResolver);
    }

    private void assertRejected() {
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(exceptionResolver)
                .resolveException(
                        any(),
                        any(),
                        isNull(),
                        argThat(ex -> ex instanceof ApplicationException applicationException
                                && applicationException.getErrorCode() == ErrorCode.INVALID_TOKEN));
    }
}
