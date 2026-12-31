package com.backend.elearning.review.internal;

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
public class ReviewMediaUsage implements MediaUsage {

    ReviewRepository reviewRepository;

    @Override
    public Set<UUID> findUsedIds() {
        return reviewRepository.findMediaIds(ID_PATTERN);
    }
}
