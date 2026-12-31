package com.backend.elearning.learning.internal;

import com.backend.elearning.media.service.MediaUsage;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NoteMediaUsage implements MediaUsage {

    NoteRepository noteRepository;

    @Override
    public Set<UUID> findUsedIds() {
        return noteRepository.findMediaIds(ID_PATTERN);
    }
}
