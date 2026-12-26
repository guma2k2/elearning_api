package com.backend.elearning.identity.internal.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.RedisTestConfig;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig({RedisTestConfig.class, MfaChallengeStore.class})
// Without the first one, the test would use the Redis of the developer instead of the container.
@ImportAutoConfiguration({ServiceConnectionAutoConfiguration.class, DataRedisAutoConfiguration.class})
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
class MfaChallengeStoreTest {

    private static final String KEY_PREFIX = "elearning:mfa-challenge:";
    private static final Instant CONFIRMED = Instant.parse("2026-12-26T10:01:00.123456Z");
    private static final MfaChallenge WITH_PASSWORD =
            new MfaChallenge(new AccountRef(AccountType.STAFF, 5L), "staff@example.com", CONFIRMED, "0a1b2c");

    @Autowired
    private MfaChallengeStore store;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void findsWhatWasIssuedAsOftenAsNeeded() {
        String id = store.issue(WITH_PASSWORD);

        assertThat(store.find(id)).contains(WITH_PASSWORD);
        assertThat(store.find(id)).contains(WITH_PASSWORD);
    }

    @Test
    void keepsAChallengeWithoutAPassword() {
        MfaChallenge social =
                new MfaChallenge(new AccountRef(AccountType.STUDENT, 5L), "student@example.com", CONFIRMED, null);

        assertThat(store.find(store.issue(social))).contains(social);
    }

    @Test
    void keepsAnEmailWithSpecialCharacters() {
        MfaChallenge challenge =
                new MfaChallenge(new AccountRef(AccountType.STUDENT, 5L), "\"a|b:c\"@example.com", CONFIRMED, "0a1b2c");

        assertThat(store.find(store.issue(challenge))).contains(challenge);
    }

    @Test
    void anAccountCanHaveSeveralChallenges() {
        String first = store.issue(WITH_PASSWORD);
        String second = store.issue(WITH_PASSWORD);

        assertThat(first).isNotEqualTo(second).hasSize(43);
        assertThat(store.delete(first)).isTrue();
        assertThat(store.find(second)).contains(WITH_PASSWORD);
    }

    /** Only the request that really deleted the challenge may create a session. */
    @Test
    void onlyTheFirstDeleteSucceeds() {
        String id = store.issue(WITH_PASSWORD);

        assertThat(store.delete(id)).isTrue();
        assertThat(store.delete(id)).isFalse();
        assertThat(store.find(id)).isEmpty();
    }

    @Test
    void anUnknownChallengeIsNotFound() {
        assertThat(store.find("unknown")).isEmpty();
        assertThat(store.delete("unknown")).isFalse();
    }

    @Test
    void expiresAfterFiveMinutes() {
        String id = store.issue(WITH_PASSWORD);

        assertThat(Duration.ofSeconds(redisTemplate.getExpire(KEY_PREFIX + id)))
                .isBetween(Duration.ofMinutes(4), Duration.ofMinutes(5));
    }
}
