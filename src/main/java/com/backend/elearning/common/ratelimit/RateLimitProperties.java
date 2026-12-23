package com.backend.elearning.common.ratelimit;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("rate-limit")
public record RateLimitProperties(Map<RateLimitRule, Limit> rules) {

    public record Limit(long capacity, Duration period) {}
}
