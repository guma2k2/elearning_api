package com.backend.elearning.media.model;

import java.util.UUID;

public record VideoVM(UUID id, String fileName, long sizeBytes) {}
