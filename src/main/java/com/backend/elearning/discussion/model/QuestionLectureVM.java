package com.backend.elearning.discussion.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.LectureGetVM;

public record QuestionLectureVM(
        Long id,
        String title,
        String description,
        DiscussionAuthor student,
        LectureGetVM lecture,
        String createdAt,
        String updatedAt) {

    public static final QuestionLectureVM fromModel(QuestionLecture questionLecture) {
        LectureGetVM lectureGetVM = LectureGetVM.fromModel(questionLecture.getLecture());
        String createdAt = questionLecture.getCreatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(questionLecture.getCreatedAt())
                : "";
        String updatedAt = questionLecture.getUpdatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(questionLecture.getUpdatedAt())
                : "";
        return new QuestionLectureVM(
                questionLecture.getId(),
                questionLecture.getTitle(),
                questionLecture.getDescription(),
                DiscussionAuthor.from(questionLecture.getStudent()),
                lectureGetVM,
                createdAt,
                updatedAt);
    }
}
