package com.backend.elearning.media.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record VideoPostVM(
        @NotBlank(message = "file_name must not be blank")
        @Size(max = 255, message = "file_name must have at most 255 characters")
        String fileName,

        @NotNull(message = "content_type must not be null") String contentType,

        @Positive(message = "content_length must be positive")
        long contentLength) {}
