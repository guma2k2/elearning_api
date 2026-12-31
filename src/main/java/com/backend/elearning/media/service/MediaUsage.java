package com.backend.elearning.media.service;

import java.util.Set;
import java.util.UUID;

/**
 * Where people can put the link of an image or file. Each module implements it for its own tables, because media cannot
 * call them. A text that is left out here loses its images after a day.
 */
public interface MediaUsage {

    /** Finds the ids in lower-case text, in every form of a link. */
    String ID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    /** May also return ids that belong to nothing. */
    Set<UUID> findUsedIds();
}
