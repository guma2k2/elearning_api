package com.backend.elearning.discussion.model;

import com.backend.elearning.course.model.LectureGetVM;
import java.time.Instant;

public record QuestionLectureVM(
        Long id,
        String title,
        String description,
        DiscussionAuthor student,
        LectureGetVM lecture,
        Instant createdAt,
        Instant updatedAt) {

    public static final QuestionLectureVM fromModel(QuestionLecture questionLecture) {
        LectureGetVM lectureGetVM = LectureGetVM.fromModel(questionLecture.getLecture());
        return new QuestionLectureVM(
                questionLecture.getId(),
                questionLecture.getTitle(),
                questionLecture.getDescription(),
                DiscussionAuthor.from(questionLecture.getStudent()),
                lectureGetVM,
                questionLecture.getCreatedAt(),
                questionLecture.getUpdatedAt());
    }
}
