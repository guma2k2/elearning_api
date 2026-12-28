package com.backend.elearning.discussion.model;

import com.backend.elearning.course.model.LectureGetVM;
import java.time.Instant;
import java.util.List;

public record QuestionLectureGetVM(
        Long id,
        String title,
        String description,
        DiscussionAuthor student,
        LectureGetVM lecture,
        Instant createdAt,
        Instant updatedAt,
        List<AnswerLecture> answers) {
    public static QuestionLectureGetVM fromModel(QuestionLecture questionLecture, List<AnswerLecture> answers) {
        LectureGetVM lectureGetVM = LectureGetVM.fromModel(questionLecture.getLecture());
        return new QuestionLectureGetVM(
                questionLecture.getId(),
                questionLecture.getTitle(),
                questionLecture.getDescription(),
                DiscussionAuthor.from(questionLecture.getStudent()),
                lectureGetVM,
                questionLecture.getCreatedAt(),
                questionLecture.getUpdatedAt(),
                answers);
    }
}
