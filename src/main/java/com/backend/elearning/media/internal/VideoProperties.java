package com.backend.elearning.media.internal;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("media.video")
public record VideoProperties(@NotNull Duration linkTtl) {}
