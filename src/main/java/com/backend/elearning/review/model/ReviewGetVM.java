package com.backend.elearning.review.model;

import java.time.Instant;

public record ReviewGetVM(Long id, String content, int ratingStar, String status, Instant updatedAt, String reason) {
    public static ReviewGetVM fromModel(Review review) {
        String reason = review.getReasonRefused() != null ? review.getReasonRefused() : "";
        return new ReviewGetVM(
                review.getId(),
                review.getContent(),
                review.getRatingStar(),
                review.getStatus().name(),
                review.getUpdatedAt(),
                reason);
    }
}
