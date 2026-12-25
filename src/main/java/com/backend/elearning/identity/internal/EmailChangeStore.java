package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.PendingEmailChange;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** The one email change each student is waiting to confirm. Redis removes it once its codes expire. */
@Component
@RequiredArgsConstructor
public class EmailChangeStore {

    private static final String KEY_PREFIX = "elearning:email-change:";
    private static final String SEPARATOR = ":";
    private static final int PARTS = 3;

    private final StringRedisTemplate redisTemplate;

    /** Replaces any earlier change. Kept in one value, so the codes and the new email are saved and expire together. */
    public void save(Long studentId, PendingEmailChange change) {
        // The email comes last because it may contain the separator. Codes are only digits.
        String value = String.join(SEPARATOR, change.currentEmailCode(), change.newEmailCode(), change.newEmail());
        redisTemplate.opsForValue().set(KEY_PREFIX + studentId, value, VerificationCodeIssuer.TIME_TO_LIVE);
    }

    public Optional<PendingEmailChange> find(Long studentId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(KEY_PREFIX + studentId))
                .map(value -> value.split(SEPARATOR, PARTS))
                .map(parts -> new PendingEmailChange(parts[0], parts[1], parts[2]));
    }

    public void delete(Long studentId) {
        redisTemplate.delete(KEY_PREFIX + studentId);
    }
}
