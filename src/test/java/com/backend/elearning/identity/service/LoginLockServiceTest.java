package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.identity.internal.LoginAttemptStore;
import com.backend.elearning.identity.model.AccountLockout;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;

@ExtendWith(MockitoExtension.class)
class LoginLockServiceTest {

    private static final String EMAIL = "student@example.com";
    private static final AccountLockout TURNED_ON = AccountLockout.DEFAULT;
    private static final AccountLockout TURNED_OFF = new AccountLockout(false, 10, 15, 15);
    private static final Supplier<String> REFUSED = () -> {
        throw new ApplicationException(ErrorCode.AUTH_ERROR);
    };

    @Mock
    private SecuritySettingsService securitySettingsService;

    @Mock
    private LoginAttemptStore loginAttemptStore;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private TotpService totpService;

    @Mock
    private Supplier<String> login;

    @InjectMocks
    private LoginLockService loginLockService;

    @Test
    void aLockedEmailIsRefusedWithoutCheckingThePassword() {
        when(securitySettingsService.getAccountLockout()).thenReturn(TURNED_ON);
        when(loginAttemptStore.reserve(EMAIL, TURNED_ON)).thenReturn(Optional.of(Duration.ofMillis(839_001)));

        assertThatThrownBy(() -> loginLockService.attempt(EMAIL, login))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_LOCKED))
                .hasMessage("Too many failed logins. Try again in 840 seconds");

        verifyNoInteractions(login, rateLimiter);
    }

    @Test
    void theCountIsRemovedOnlyAfterTheLogin() {
        when(securitySettingsService.getAccountLockout()).thenReturn(TURNED_ON);
        when(login.get()).thenAnswer(_ -> {
            verify(loginAttemptStore, never()).clear(anyString());
            return "token";
        });

        assertThat(loginLockService.attempt(EMAIL, login)).isEqualTo("token");

        verify(loginAttemptStore).clear(EMAIL);
        verify(loginAttemptStore, never()).fail(any(), any());
    }

    @Test
    void aSystemErrorIsNotAFailure() {
        when(securitySettingsService.getAccountLockout()).thenReturn(TURNED_ON);
        when(login.get()).thenThrow(new IllegalStateException("database is down"));

        assertThatThrownBy(() -> loginLockService.attempt(EMAIL, login)).isInstanceOf(IllegalStateException.class);

        verify(loginAttemptStore, never()).fail(any(), any());
        verify(loginAttemptStore, never()).clear(any());
    }

    @Test
    void withoutRedisLoginsAreNotLimited() {
        when(securitySettingsService.getAccountLockout()).thenReturn(TURNED_ON);
        RedisConnectionFailureException down = new RedisConnectionFailureException("down");
        when(loginAttemptStore.reserve(EMAIL, TURNED_ON)).thenThrow(down);
        when(loginAttemptStore.fail(EMAIL, TURNED_ON)).thenThrow(down);
        doThrow(down).when(loginAttemptStore).clear(EMAIL);

        assertThat(loginLockService.attempt(EMAIL, () -> "token")).isEqualTo("token");
        assertThatThrownBy(() -> loginLockService.attempt(EMAIL, REFUSED))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.AUTH_ERROR));
    }

    @Test
    void whileLockoutIsOffTheOldLimitCounts() {
        when(securitySettingsService.getAccountLockout()).thenReturn(TURNED_OFF);

        assertThatThrownBy(() -> loginLockService.attempt(EMAIL, REFUSED)).isInstanceOf(ApplicationException.class);
        verify(rateLimiter).consume(RateLimitRule.LOGIN, EMAIL);
        verify(rateLimiter, never()).reset(any(), any());

        assertThat(loginLockService.attempt(EMAIL, () -> "token")).isEqualTo("token");
        verify(rateLimiter).reset(RateLimitRule.LOGIN, EMAIL);
        verifyNoInteractions(loginAttemptStore);
    }
}
