package com.backend.elearning.identity.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record SessionVm(
        UUID id,
        @Nullable String userAgent,
        String ipAddress,
        Instant createdAt,
        Instant lastSeenAt,
        Instant expiresAt,
        boolean current) {

    public static SessionVm fromModel(LoginSession session, UUID currentId) {
        return new SessionVm(
                session.getId(),
                session.getUserAgent(),
                session.getIpAddress(),
                session.getCreatedAt(),
                session.getLastSeenAt(),
                session.getExpiresAt(),
                session.getId().equals(currentId));
    }
}
