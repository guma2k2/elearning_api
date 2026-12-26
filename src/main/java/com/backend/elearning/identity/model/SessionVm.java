package com.backend.elearning.identity.model;

import java.time.Instant;
import java.time.ZoneId;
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
                // Auditing stores the time of the server without its zone.
                session.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant(),
                session.getLastSeenAt(),
                session.getExpiresAt(),
                session.getId().equals(currentId));
    }
}
