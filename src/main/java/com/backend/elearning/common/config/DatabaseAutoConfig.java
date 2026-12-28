package com.backend.elearning.common.config;

import com.backend.elearning.common.util.UtcClock;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditingTime")
public class DatabaseAutoConfig {

    /** The default has nanoseconds, so a response could show a time that differs from the saved one. */
    @Bean
    public DateTimeProvider auditingTime() {
        return () -> Optional.of(UtcClock.read());
    }
}
