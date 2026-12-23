package com.backend.elearning.service;

import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetTokenStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> values;

    private PasswordResetTokenStore store;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(values);
        store = new PasswordResetTokenStore(redisTemplate);
    }

    @Test
    void issuesARandomTokenThatExpires() {
        String first = store.issue("a@example.com");
        String second = store.issue("a@example.com");

        assertThat(first).hasSize(43).isNotEqualTo(second);
        verify(values).set("elearning:password-reset:" + first, "a@example.com", Duration.ofMinutes(15));
    }

    @Test
    void redeemingRemovesTheToken() {
        when(values.getAndDelete("elearning:password-reset:token")).thenReturn("a@example.com", (String) null);

        assertThat(store.redeem("token")).contains("a@example.com");
        assertThat(store.redeem("token")).isEmpty();
    }
}
