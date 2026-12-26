package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.AccountLockout;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** The failed logins and the lock of each email. Every change is one script, so no count can stay without an expiry. */
@Component
@RequiredArgsConstructor
public class LoginAttemptStore {

    private static final String FAILURES_KEY_PREFIX = "elearning:login-fail:";
    private static final String LOCK_KEY_PREFIX = "elearning:login-lock:";

    /** Both scripts return the milliseconds until the lock ends, or 0 when the email is not locked. */
    private static final RedisScript<Long> RESERVE = RedisScript.of("""
            local left = redis.call('PTTL', KEYS[2])
            if left > 0 then
                return left
            end
            local count = redis.call('INCR', KEYS[1])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            if count <= tonumber(ARGV[1]) then
                return 0
            end
            redis.call('DEL', KEYS[1])
            redis.call('SET', KEYS[2], '1', 'PX', ARGV[2])
            return tonumber(ARGV[2])
            """, Long.class);

    private static final RedisScript<Long> FAIL = RedisScript.of("""
            local left = redis.call('PTTL', KEYS[2])
            if left > 0 then
                return left
            end
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count < tonumber(ARGV[1]) then
                return 0
            end
            redis.call('DEL', KEYS[1])
            redis.call('SET', KEYS[2], '1', 'PX', ARGV[2])
            return tonumber(ARGV[2])
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    /**
     * Counts an attempt before its password is checked. Otherwise many requests at once could try more passwords than
     * allowed. Returns the time left if the email is locked, and the password must then not be checked.
     */
    public Optional<Duration> reserve(String email, AccountLockout lockout) {
        return run(RESERVE, email, lockout);
    }

    /** Locks the email if the refused attempt was the last one allowed. Returns the time left if it is locked. */
    public Optional<Duration> fail(String email, AccountLockout lockout) {
        return run(FAIL, email, lockout);
    }

    /** Removes the count and the lock. */
    public void clear(String email) {
        redisTemplate.delete(keys(email));
    }

    private Optional<Duration> run(RedisScript<Long> script, String email, AccountLockout lockout) {
        Long millisLeft = redisTemplate.execute(
                script,
                keys(email),
                lockout.threshold().toString(),
                String.valueOf(Duration.ofMinutes(lockout.lockoutMinutes()).toMillis()),
                String.valueOf(Duration.ofMinutes(lockout.resetAfterMinutes()).toMillis()));
        return millisLeft > 0 ? Optional.of(Duration.ofMillis(millisLeft)) : Optional.empty();
    }

    // Compared like in RateLimiter. The login also accepts a missing email.
    private static List<String> keys(String email) {
        String normalizedEmail = String.valueOf(email).trim().toLowerCase(Locale.ROOT);
        return List.of(FAILURES_KEY_PREFIX + normalizedEmail, LOCK_KEY_PREFIX + normalizedEmail);
    }
}
