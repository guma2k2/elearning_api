package com.backend.elearning.review.model;

import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;
import java.time.Instant;

public record ReviewVM(
        Long id,
        String content,
        int ratingStar,
        UserGetVM student,
        Instant created_at,
        Instant updated_at,
        String status,
        String reason) {

    public static ReviewVM fromModel(Review review) {
        Student student = review.getStudent();
        String reason = review.getReasonRefused() != null ? review.getReasonRefused() : "";
        return new ReviewVM(
                review.getId(),
                review.getContent(),
                review.getRatingStar(),
                UserGetVM.fromModelStudent(student),
                review.getCreatedAt(),
                review.getUpdatedAt(),
                review.getStatus().name(),
                reason);
    }
}
