package com.backend.elearning.identity.internal.mfa;

import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Logins that still need a code. Errors of Redis are not handled here on purpose: a login must fail when its challenge
 * cannot be read or deleted.
 */
@Component
@RequiredArgsConstructor
public class MfaChallengeStore {

    private static final String KEY_PREFIX = "elearning:mfa-challenge:";
    private static final Duration TIME_TO_LIVE = Duration.ofMinutes(5);
    private static final int ID_BYTES = 32;
    private static final String SEPARATOR = "|";
    private static final int PARTS = 5;

    private final SecureRandom secureRandom = new SecureRandom();
    private final StringRedisTemplate redisTemplate;

    /** Returns the id of the new challenge. */
    public String issue(MfaChallenge challenge) {
        byte[] randomBytes = new byte[ID_BYTES];
        secureRandom.nextBytes(randomBytes);
        String challengeId = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        redisTemplate.opsForValue().set(KEY_PREFIX + challengeId, toValue(challenge), TIME_TO_LIVE);
        return challengeId;
    }

    /** Keeps the challenge, so the person can try again after a wrong code. */
    public Optional<MfaChallenge> find(String challengeId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(KEY_PREFIX + challengeId))
                .map(MfaChallengeStore::fromValue);
    }

    /** False when the challenge was already used or has expired. Then no session may be created. */
    public boolean delete(String challengeId) {
        return Boolean.TRUE.equals(redisTemplate.delete(KEY_PREFIX + challengeId));
    }

    private static String toValue(MfaChallenge challenge) {
        // The email comes last because it may contain the separator.
        return String.join(
                SEPARATOR,
                challenge.account().type().name(),
                challenge.account().id().toString(),
                challenge.mfaConfirmedAt().toString(),
                Objects.requireNonNullElse(challenge.passwordFingerprint(), ""),
                challenge.email());
    }

    private static MfaChallenge fromValue(String value) {
        String[] parts = value.split(Pattern.quote(SEPARATOR), PARTS);
        AccountRef account = new AccountRef(AccountType.valueOf(parts[0]), Long.valueOf(parts[1]));
        String passwordFingerprint = parts[3].isEmpty() ? null : parts[3];
        return new MfaChallenge(account, parts[4], Instant.parse(parts[2]), passwordFingerprint);
    }
}
