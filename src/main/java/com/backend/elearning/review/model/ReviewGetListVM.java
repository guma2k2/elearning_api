package com.backend.elearning.review.model;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;
import java.time.Instant;

public record ReviewGetListVM(
        Long id,
        String content,
        int ratingStar,
        UserGetVM student,
        CourseGetVM course,
        Instant createdAt,
        Instant updatedAt,
        String status,
        String reason) {

    public static ReviewGetListVM fromModel(Review review) {
        Student student = review.getStudent();
        Course course = review.getCourse();
        CourseGetVM courseGetVM = CourseGetVM.fromModel(course);
        String reason = review.getReasonRefused() != null ? review.getReasonRefused() : "";
        return new ReviewGetListVM(
                review.getId(),
                review.getContent(),
                review.getRatingStar(),
                UserGetVM.fromModelStudent(student),
                courseGetVM,
                review.getCreatedAt(),
                review.getUpdatedAt(),
                review.getStatus().name(),
                reason);
    }
}
