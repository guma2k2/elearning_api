package com.backend.elearning.media.internal;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("media.video")
public record VideoProperties(
        @NotNull DataSize maxSize, @NotNull Duration linkTtl) {}
