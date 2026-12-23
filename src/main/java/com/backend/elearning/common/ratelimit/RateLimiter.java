package com.backend.elearning.common.ratelimit;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitProperties.Limit;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeoutException;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisException;
import io.lettuce.core.api.async.RedisAsyncCommands;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.function.Function;

/** Token buckets kept in Redis. Requests are allowed when Redis is unavailable. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private static final String KEY_PREFIX = "elearning:rate-limit:";
    private static final Duration REQUEST_TIMEOUT = Duration.ofMillis(500);
    private static final Duration EXPIRY_MARGIN = Duration.ofMinutes(1);

    private final StringRedisTemplate redisTemplate;
    private final RateLimitProperties properties;

    public void consume(RateLimitRule rule, String subject) {
        Limit limit = properties.rules().get(rule);
        ConsumptionProbe probe;
        try {
            probe = withBuckets(buckets -> buckets
                    .getProxy(key(rule, subject), () -> configuration(limit))
                    .tryConsumeAndReturnRemaining(1));
        } catch (DataAccessException | RedisException | TimeoutException e) {
            log.warn("Rate limit {} skipped, Redis is unavailable: {}", rule, e.getMessage());
            return;
        }
        if (!probe.isConsumed()) {
            long secondsToWait = Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds() + 1;
            throw new ApplicationException(ErrorCode.TOO_MANY_REQUESTS, secondsToWait);
        }
    }

    public void reset(RateLimitRule rule, String subject) {
        try {
            redisTemplate.delete(new String(key(rule, subject), StandardCharsets.UTF_8));
        } catch (DataAccessException e) {
            log.warn("Rate limit {} not reset, Redis is unavailable: {}", rule, e.getMessage());
        }
    }

    // Uses Spring's connection, so the app can start and recover without Redis.
    @SuppressWarnings("unchecked")
    private <T> T withBuckets(Function<ProxyManager<byte[]>, T> action) {
        return redisTemplate.execute((RedisCallback<T>) connection -> action.apply(
                Bucket4jLettuce.casBasedBuilder((RedisAsyncCommands<byte[], byte[]>) connection.getNativeConnection())
                        .requestTimeout(REQUEST_TIMEOUT)
                        .expirationAfterWrite(ExpirationAfterWriteStrategy
                                .basedOnTimeForRefillingBucketUpToMax(EXPIRY_MARGIN))
                        .build()));
    }

    private BucketConfiguration configuration(Limit limit) {
        return BucketConfiguration.builder()
                .addLimit(bandwidth -> bandwidth.capacity(limit.capacity())
                        .refillGreedy(limit.capacity(), limit.period()))
                .build();
    }

    private byte[] key(RateLimitRule rule, String subject) {
        String normalizedSubject = String.valueOf(subject).trim().toLowerCase(Locale.ROOT);
        return (KEY_PREFIX + rule.name().toLowerCase(Locale.ROOT) + ":" + normalizedSubject)
                .getBytes(StandardCharsets.UTF_8);
    }
}
