package com.backend.elearning.order.internal;

import com.backend.elearning.common.config.JsonCaches;
import com.backend.elearning.course.model.CourseListGetVM;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.List;

@Configuration
public class OrderCacheConfig {

    public static final String BEST_SELLERS = "best-sellers";

    private static final Duration BEST_SELLERS_TTL = Duration.ofMinutes(5);

    @Bean
    public RedisCacheManagerBuilderCustomizer orderCacheCustomizer() {
        return builder -> JsonCaches.register(
                builder, BEST_SELLERS, BEST_SELLERS_TTL, new TypeReference<List<CourseListGetVM>>() { });
    }
}
