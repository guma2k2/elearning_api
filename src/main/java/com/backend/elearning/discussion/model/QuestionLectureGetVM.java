package com.backend.elearning.discussion.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.LectureGetVM;
import com.backend.elearning.identity.model.UserGetVM;
import java.util.List;

public record QuestionLectureGetVM(
        Long id,
        String title,
        String description,
        UserGetVM student,
        LectureGetVM lecture,
        String createdAt,
        String updatedAt,
        List<AnswerLecture> answers) {
    public static QuestionLectureGetVM fromModel(QuestionLecture questionLecture, List<AnswerLecture> answers) {
        LectureGetVM lectureGetVM = LectureGetVM.fromModel(questionLecture.getLecture());
        UserGetVM userGetVM = UserGetVM.fromModelStudent(questionLecture.getStudent());
        String createdAt = questionLecture.getCreatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(questionLecture.getCreatedAt())
                : "";
        String updatedAt = questionLecture.getUpdatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(questionLecture.getUpdatedAt())
                : "";
        return new QuestionLectureGetVM(
                questionLecture.getId(),
                questionLecture.getTitle(),
                questionLecture.getDescription(),
                userGetVM,
                lectureGetVM,
                createdAt,
                updatedAt,
                answers);
    }
}
