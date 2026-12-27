package com.backend.elearning.learning.internal;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CourseProgressReader {
    LearningLectureRepository learningLectureRepository;
    LearningQuizRepository learningQuizRepository;

    public CourseProgress read(String studentEmail, Long courseId) {
        return new CourseProgress(
                byItem(learningLectureRepository.findProgress(studentEmail, courseId)),
                byItem(learningQuizRepository.findProgress(studentEmail, courseId)));
    }

    private static Map<Long, ItemProgress> byItem(List<ItemProgress> items) {
        return items.stream().collect(Collectors.toMap(ItemProgress::itemId, Function.identity()));
    }
}
