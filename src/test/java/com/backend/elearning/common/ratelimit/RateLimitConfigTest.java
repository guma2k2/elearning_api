package com.backend.elearning.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.common.ratelimit.RateLimitProperties.Limit;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Reads the limits from the real application.yml. */
class RateLimitConfigTest {

    /** A rule without a limit would fail only when a request uses it. */
    @Test
    void everyRuleHasALimit() {
        withRules(rules -> assertThat(rules).containsOnlyKeys(RateLimitRule.values()));
    }

    @Test
    void mfaCodesAreLimitedToFiveIn15Minutes() {
        Limit expected = new Limit(5, Duration.ofMinutes(15));

        withRules(rules -> assertThat(rules)
                .containsEntry(RateLimitRule.MFA_LOGIN, expected)
                .containsEntry(RateLimitRule.MFA_SETTINGS, expected));
    }

    private static void withRules(Consumer<Map<RateLimitRule, Limit>> check) {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(PropertiesOnly.class)
                .run(context ->
                        check.accept(context.getBean(RateLimitProperties.class).rules()));
    }

    @Configuration
    @EnableConfigurationProperties(RateLimitProperties.class)
    static class PropertiesOnly {}
}
