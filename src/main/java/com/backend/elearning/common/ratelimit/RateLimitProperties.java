package com.backend.elearning.common.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

@ConfigurationProperties("rate-limit")
public record RateLimitProperties(Map<RateLimitRule, Limit> rules) {

    public record Limit(long capacity, Duration period) {
    }
}
