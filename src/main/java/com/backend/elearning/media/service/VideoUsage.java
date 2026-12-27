package com.backend.elearning.media.service;

import java.util.Set;
import java.util.UUID;

/** Implemented by the course module, which owns lectures. It is declared here because media cannot call course. */
public interface VideoUsage {

    /** Returns the videos of all visible lectures. */
    Set<UUID> findUsedIds();

    boolean isUsed(UUID videoId);
}
