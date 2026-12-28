package com.backend.elearning.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.backend.elearning.RedisTestConfig;
import com.backend.elearning.identity.model.PendingEmailChange;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig({RedisTestConfig.class, VerificationCodeStore.class, EmailChangeStore.class})
// Without the first one, the test would use the Redis of the developer instead of the container.
@ImportAutoConfiguration({ServiceConnectionAutoConfiguration.class, DataRedisAutoConfiguration.class})
class CodeStoresTest {

    private static final String CODE_KEY = "elearning:verification-code:7";
    private static final String CHANGE_KEY = "elearning:email-change:7";
    private static final PendingEmailChange CHANGE = new PendingEmailChange("111111", "222222", "new@example.com");

    @Autowired
    private VerificationCodeStore verificationCodeStore;

    @Autowired
    private EmailChangeStore emailChangeStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void cleanUp() {
        for (long studentId : new long[] {7L, 8L}) {
            verificationCodeStore.delete(studentId);
            emailChangeStore.delete(studentId);
        }
    }

    @Test
    void keepsOnlyTheLatestCodeOfEachStudent() {
        verificationCodeStore.save(7L, "111111");
        verificationCodeStore.save(7L, "222222");
        verificationCodeStore.save(8L, "333333");

        assertThat(verificationCodeStore.find(7L)).contains("222222");
        verificationCodeStore.delete(7L);
        assertThat(verificationCodeStore.find(7L)).isEmpty();
        assertThat(verificationCodeStore.find(8L)).contains("333333");
    }

    @Test
    void keepsOnlyTheLatestEmailChangeOfEachStudent() {
        PendingEmailChange withSeparator = new PendingEmailChange("333333", "444444", "\"a:b\"@example.com");
        emailChangeStore.save(7L, CHANGE);
        emailChangeStore.save(7L, withSeparator);
        emailChangeStore.save(8L, CHANGE);

        assertThat(emailChangeStore.find(7L)).contains(withSeparator);
        emailChangeStore.delete(7L);
        assertThat(emailChangeStore.find(7L)).isEmpty();
        assertThat(emailChangeStore.find(8L)).contains(CHANGE);
    }

    @Test
    void codesExpireAfterFifteenMinutes() {
        verificationCodeStore.save(7L, "111111");
        emailChangeStore.save(7L, CHANGE);

        for (String key : new String[] {CODE_KEY, CHANGE_KEY}) {
            assertThat(redisTemplate.getExpire(key)).isBetween(890L, 900L);
            redisTemplate.expire(key, Duration.ofMillis(1));
        }

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertThat(verificationCodeStore.find(7L)).isEmpty();
            assertThat(emailChangeStore.find(7L)).isEmpty();
        });
    }
}
