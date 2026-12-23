package com.backend.elearning.common.config;

import java.time.Duration;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.cache.RedisCacheManager.RedisCacheManagerBuilder;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JsonCaches {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    public static void register(
            RedisCacheManagerBuilder builder, String name, Duration timeToLive, TypeReference<?> type) {
        builder.withCacheConfiguration(
                name,
                builder.cacheDefaults()
                        .entryTtl(timeToLive)
                        .disableCachingNullValues()
                        .serializeValuesWith(SerializationPair.fromSerializer(serializer(type))));
    }

    public static JacksonJsonRedisSerializer<Object> serializer(TypeReference<?> type) {
        return new JacksonJsonRedisSerializer<>(
                JSON_MAPPER, JSON_MAPPER.getTypeFactory().constructType(type));
    }
}
