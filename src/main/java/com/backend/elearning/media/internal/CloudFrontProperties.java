package com.backend.elearning.media.internal;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The key is only read when a link is signed, so that the app also starts with placeholder values. */
@Validated
@ConfigurationProperties("media.cloudfront")
public record CloudFrontProperties(
        @NotBlank String keyPairId, @NotBlank String privateKey) {}
