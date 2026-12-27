package com.backend.elearning.review.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;

public record ReviewGetListVM(
        Long id,
        String content,
        int ratingStar,
        UserGetVM student,
        CourseGetVM course,
        String createdAt,
        String updatedAt,
        String status,
        String reason) {

    public static ReviewGetListVM fromModel(Review review) {
        Student student = review.getStudent();
        Course course = review.getCourse();
        CourseGetVM courseGetVM = CourseGetVM.fromModel(course);
        String createdAt =
                review.getCreatedAt() != null ? DateTimeUtils.convertLocalDateTimeToString(review.getCreatedAt()) : "";
        String updatedAt =
                review.getUpdatedAt() != null ? DateTimeUtils.convertLocalDateTimeToString(review.getUpdatedAt()) : "";
        String reason = review.getReasonRefused() != null ? review.getReasonRefused() : "";
        return new ReviewGetListVM(
                review.getId(),
                review.getContent(),
                review.getRatingStar(),
                UserGetVM.fromModelStudent(student),
                courseGetVM,
                createdAt,
                updatedAt,
                review.getStatus().name(),
                reason);
    }
}
