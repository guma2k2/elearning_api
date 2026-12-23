package com.backend.elearning.media.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record PresignedUploadPostVM(
        @NotBlank String type,
        @NotBlank String contentType,
        @Positive long contentLength
) {
}
