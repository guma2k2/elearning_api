package com.backend.elearning.course.internal;

import com.backend.elearning.media.service.MediaUsage;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CourseMediaUsage implements MediaUsage {

    CategoryRepository categoryRepository;
    CourseRepository courseRepository;
    SectionRepository sectionRepository;
    LectureRepository lectureRepository;
    QuizRepository quizRepository;

    @Override
    public Set<UUID> findUsedIds() {
        Set<UUID> ids = new HashSet<>();
        ids.addAll(categoryRepository.findMediaIds(ID_PATTERN));
        ids.addAll(courseRepository.findMediaIds(ID_PATTERN));
        ids.addAll(sectionRepository.findMediaIds(ID_PATTERN));
        ids.addAll(lectureRepository.findMediaIds(ID_PATTERN));
        ids.addAll(quizRepository.findMediaIds(ID_PATTERN));
        return ids;
    }
}
