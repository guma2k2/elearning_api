package com.backend.elearning.course.internal;

import com.backend.elearning.media.service.VideoUsage;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class VideoUsageImpl implements VideoUsage {

    LectureRepository lectureRepository;

    @Override
    public Set<UUID> findUsedIds() {
        return lectureRepository.findVideoIds();
    }

    @Override
    public boolean isUsed(UUID videoId) {
        return lectureRepository.existsVisibleWithVideo(videoId);
    }
}
