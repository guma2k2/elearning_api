package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitProperties;
import com.backend.elearning.common.ratelimit.RateLimitProperties.Limit;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
class RateLimiterTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    private RateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new RateLimiter(
                redisTemplate,
                new RateLimitProperties(Map.of(RateLimitRule.LOGIN, new Limit(10, Duration.ofMinutes(15)))));
    }

    @Test
    void allowsRequestsWithinTheLimit() {
        when(redisTemplate.execute(any(RedisCallback.class))).thenReturn(ConsumptionProbe.consumed(9, 0));

        assertThatCode(() -> rateLimiter.consume(RateLimitRule.LOGIN, "a@example.com"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsRequestsOverTheLimitWithTheWaitTime() {
        when(redisTemplate.execute(any(RedisCallback.class)))
                .thenReturn(ConsumptionProbe.rejected(0, Duration.ofSeconds(89).toNanos(), 0));

        assertThatThrownBy(() -> rateLimiter.consume(RateLimitRule.LOGIN, "a@example.com"))
                .isInstanceOfSatisfying(ApplicationException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS);
                    assertThat(ex.getErrorCode().getStatus()).isEqualTo("429");
                    assertThat(ex.getMessage()).contains("90 seconds");
                });
    }

    @Test
    void allowsRequestsWhenRedisIsDown() {
        when(redisTemplate.execute(any(RedisCallback.class))).thenThrow(new RedisConnectionFailureException("down"));
        when(redisTemplate.delete(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        assertThatCode(() -> {
                    rateLimiter.consume(RateLimitRule.LOGIN, "a@example.com");
                    rateLimiter.reset(RateLimitRule.LOGIN, "a@example.com");
                })
                .doesNotThrowAnyException();
    }

    @Test
    void sameEmailInAnotherCaseSharesTheLimit() {
        rateLimiter.reset(RateLimitRule.LOGIN, " A@Example.com ");

        verify(redisTemplate).delete("elearning:rate-limit:login:a@example.com");
    }
}
