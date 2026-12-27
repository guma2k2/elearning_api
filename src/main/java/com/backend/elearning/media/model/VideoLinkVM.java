package com.backend.elearning.media.model;

import java.time.Instant;

public record VideoLinkVM(String url, Instant expiresAt) {}
