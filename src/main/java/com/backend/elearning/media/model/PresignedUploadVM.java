package com.backend.elearning.media.model;

import java.time.Instant;
import java.util.Map;

public record PresignedUploadVM(
        String id,
        String uploadUrl,
        Map<String, String> headers,
        String url,
        Instant expiresAt
) {
}
