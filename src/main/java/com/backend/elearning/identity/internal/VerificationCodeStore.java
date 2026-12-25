package com.backend.elearning.identity.internal;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** The latest code sent to each student for registration or a forgotten password. Redis removes it once it expires. */
@Component
@RequiredArgsConstructor
public class VerificationCodeStore {

    private static final String KEY_PREFIX = "elearning:verification-code:";

    private final StringRedisTemplate redisTemplate;

    /** Replaces any earlier code of the student. */
    public void save(Long studentId, String code) {
        redisTemplate.opsForValue().set(KEY_PREFIX + studentId, code, VerificationCodeIssuer.TIME_TO_LIVE);
    }

    public Optional<String> find(Long studentId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(KEY_PREFIX + studentId));
    }

    public void delete(Long studentId) {
        redisTemplate.delete(KEY_PREFIX + studentId);
    }
}
