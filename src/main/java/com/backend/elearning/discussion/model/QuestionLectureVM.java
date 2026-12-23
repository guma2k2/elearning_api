package com.backend.elearning.discussion.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.LectureGetVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;

public record QuestionLectureVM(
        Long id,
        String title,
        String description,
        UserGetVM student,
        LectureGetVM lecture,
        String createdAt,
        String updatedAt) {

    public static final QuestionLectureVM fromModel(QuestionLecture questionLecture) {
        Student student = questionLecture.getStudent();
        LectureGetVM lectureGetVM = LectureGetVM.fromModel(questionLecture.getLecture());
        UserGetVM userGetVM = UserGetVM.fromModelStudent(student);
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
                userGetVM,
                lectureGetVM,
                createdAt,
                updatedAt);
    }
}
