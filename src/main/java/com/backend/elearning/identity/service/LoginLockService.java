package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.identity.internal.LoginAttemptStore;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.AccountRef;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Limits how many passwords can be tried for an email. Logins are allowed when Redis is unavailable. */
@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginLockService {

    SecuritySettingsService securitySettingsService;
    LoginAttemptStore loginAttemptStore;
    RateLimiter rateLimiter;
    TotpService totpService;

    /**
     * Runs the password step of a login. An {@link ApplicationException} from it counts as a failure. The count is reset
     * only when it returns, because a correct password alone does not prove who is trying: someone could register the
     * email of another person in different capital letters and log in there to reset the count of the real account.
     */
    public <T> T attempt(String email, Supplier<T> login) {
        // Read once, so a change by an admin during the login cannot mix the two limits.
        AccountLockout lockout = securitySettingsService.getAccountLockout();
        return lockout.enabled() ? attemptWithLockout(email, lockout, login) : attemptWithRateLimit(email, login);
    }

    private <T> T attemptWithRateLimit(String email, Supplier<T> login) {
        rateLimiter.consume(RateLimitRule.LOGIN, email);
        T result = login.get();
        rateLimiter.reset(RateLimitRule.LOGIN, email);
        return result;
    }

    private <T> T attemptWithLockout(String email, AccountLockout lockout, Supplier<T> login) {
        requireUnlocked(unlessRedisIsDown(() -> loginAttemptStore.reserve(email, lockout)));
        T result;
        try {
            result = login.get();
        } catch (ApplicationException refused) {
            requireUnlocked(unlessRedisIsDown(() -> loginAttemptStore.fail(email, lockout)));
            throw refused;
        }
        removeLock(email);
        return result;
    }

    /** For an admin, who must learn when it fails. */
    public void unlock(AccountRef account) {
        loginAttemptStore.clear(totpService.findOwner(account).getUsername());
    }

    /** Does not fail when Redis is unavailable, because the login or the new password is already saved. */
    public void removeLock(String email) {
        try {
            loginAttemptStore.clear(email);
        } catch (DataAccessException e) {
            log.warn("Login lock not removed, Redis is unavailable: {}", e.getMessage());
        }
    }

    private static Optional<Duration> unlessRedisIsDown(Supplier<Optional<Duration>> timeLeft) {
        try {
            return timeLeft.get();
        } catch (DataAccessException e) {
            log.warn("Login lockout skipped, Redis is unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static void requireUnlocked(Optional<Duration> timeLeft) {
        timeLeft.ifPresent(left -> {
            throw new ApplicationException(
                    ErrorCode.ACCOUNT_LOCKED, left.plusMillis(999).toSeconds());
        });
    }
}
