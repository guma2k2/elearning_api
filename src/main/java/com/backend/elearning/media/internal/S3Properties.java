package com.backend.elearning.media.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties("media.s3")
public record S3Properties(
        @NotBlank String region,
        @NotBlank String bucket,
        @NotNull URI publicBaseUrl
) {
}
