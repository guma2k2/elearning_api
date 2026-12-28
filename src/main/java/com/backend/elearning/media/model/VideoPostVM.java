package com.backend.elearning.media.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record VideoPostVM(
        @NotBlank(message = "{validation.file_name.not_blank}")
        @Size(max = 255, message = "{validation.file_name.max_length}")
        String fileName,

        @NotNull(message = "{validation.content_type.not_null}")
        String contentType,

        @Positive(message = "{validation.content_length.positive}")
        long contentLength) {}
