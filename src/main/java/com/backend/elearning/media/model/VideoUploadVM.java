package com.backend.elearning.media.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record VideoUploadVM(UUID id, String uploadUrl, Map<String, String> headers, Instant expiresAt) {}
