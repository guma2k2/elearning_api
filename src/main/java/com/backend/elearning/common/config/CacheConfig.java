package com.backend.elearning.common.config;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/** Each module registers its own caches with a RedisCacheManagerBuilderCustomizer. */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    private static final int SCAN_BATCH_SIZE = 100;

    // Logs and falls back to the database when Redis is unavailable.
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    // Clearing a cache must finish before the write returns, and SCAN does not block Redis as KEYS does.
    @Bean
    public RedisCacheManagerBuilderCustomizer cacheWriterCustomizer(RedisConnectionFactory connectionFactory) {
        return builder -> builder.cacheWriter(RedisCacheWriter.create(
                connectionFactory,
                writer -> writer.immediateWrites().batchStrategy(BatchStrategies.scan(SCAN_BATCH_SIZE))));
    }
}
