package com.backend.elearning.learning.internal;

import com.backend.elearning.course.model.RequiredItems;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Everything a student saved in one course, by lecture id and by quiz id. Includes items that were deleted later. */
public record CourseProgress(Map<Long, ItemProgress> lectures, Map<Long, ItemProgress> quizzes) {

    public long countUnfinished(RequiredItems required) {
        return required.count()
                - countFinished(required.lectureIds(), lectures)
                - countFinished(required.quizIds(), quizzes);
    }

    int percentFinished(RequiredItems required) {
        return required.count() == 0
                ? 0
                : (int) ((required.count() - countUnfinished(required)) * 100 / required.count());
    }

    Optional<LocalDateTime> lastActivity() {
        return Stream.of(lectures, quizzes)
                .flatMap(items -> items.values().stream())
                .map(ItemProgress::accessTime)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder());
    }

    private static long countFinished(Set<Long> ids, Map<Long, ItemProgress> items) {
        return ids.stream()
                .map(items::get)
                .filter(Objects::nonNull)
                .filter(ItemProgress::finished)
                .count();
    }
}
