package com.backend.elearning.learning.internal;

import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.ECurriculumType;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.learning.model.LearningQuizVM;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

/** Adds what a student saved to the content of a course. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningScreen {
    CourseProgressReader courseProgressReader;
    QuizAttemptRepository quizAttemptRepository;

    /** Also hides the correct answers of quizzes that the student has not finished. Changes the given content. */
    CourseLearningVm withProgress(CourseLearningVm content, String studentEmail) {
        Long courseId = content.course().id();
        CourseProgress progress = courseProgressReader.read(studentEmail, courseId);
        Map<Long, Integer> bestScores = quizAttemptRepository.findBestScores(studentEmail, courseId).stream()
                .collect(Collectors.toMap(QuizBestScore::quizId, QuizBestScore::score));
        content.course()
                .sections()
                .forEach(section -> section.curriculums().replaceAll(item -> withProgress(item, progress, bestScores)));
        return lastUsed(content, progress)
                .map(last -> new CourseLearningVm(
                        content.course(),
                        last.sectionId(),
                        last.saved().itemId(),
                        last.saved().watchingSecond(),
                        last.type().name()))
                .orElse(content);
    }

    private static Curriculum withProgress(Curriculum item, CourseProgress progress, Map<Long, Integer> bestScores) {
        Optional<ItemProgress> saved = find(item, progress);
        boolean finished = saved.map(ItemProgress::finished).orElse(false);
        return switch (item) {
            case LectureVm lecture -> {
                lecture.setFinished(finished);
                lecture.setWatchingSecond(
                        saved.map(ItemProgress::watchingSecond).orElse(0));
                yield lecture;
            }
            case QuizVM quiz -> new LearningQuizVM(quiz, finished, bestScores.get(quiz.getId()));
            default -> item;
        };
    }

    /** Deleted items are not in the content, so they are never the last one. */
    private static Optional<LastUsed> lastUsed(CourseLearningVm content, CourseProgress progress) {
        return content.course().sections().stream()
                .flatMap(section -> section.curriculums().stream()
                        .flatMap(item -> find(item, progress).stream()
                                .map(saved -> new LastUsed(section.id(), item.getType(), saved))))
                .max(Comparator.comparing(LastUsed::accessTime, Comparator.nullsFirst(Comparator.naturalOrder())));
    }

    private static Optional<ItemProgress> find(Curriculum item, CourseProgress progress) {
        return Optional.ofNullable(
                (item.getType() == ECurriculumType.lecture ? progress.lectures() : progress.quizzes())
                        .get(item.getId()));
    }

    private record LastUsed(Long sectionId, ECurriculumType type, ItemProgress saved) {
        LocalDateTime accessTime() {
            return saved.accessTime();
        }
    }
}
