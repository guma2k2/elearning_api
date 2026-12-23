package com.backend.elearning.review.model;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserGetVM;

public record ReviewVM(
        Long id,
        String content,
        int ratingStar,
        UserGetVM student,
        String created_at,
        String updated_at,
        String status,
        String reason) {

    public static ReviewVM fromModel(Review review) {
        Student student = review.getStudent();
        String createdAt =
                review.getCreatedAt() != null ? DateTimeUtils.convertLocalDateTimeToString(review.getCreatedAt()) : "";
        String updatedAt =
                review.getUpdatedAt() != null ? DateTimeUtils.convertLocalDateTimeToString(review.getUpdatedAt()) : "";
        String reason = review.getReasonRefused() != null ? review.getReasonRefused() : "";
        return new ReviewVM(
                review.getId(),
                review.getContent(),
                review.getRatingStar(),
                UserGetVM.fromModelStudent(student),
                createdAt,
                updatedAt,
                review.getStatus().name(),
                reason);
    }
}
