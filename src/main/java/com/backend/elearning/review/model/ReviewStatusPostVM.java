package com.backend.elearning.review.model;

public record ReviewStatusPostVM(
        ReviewStatus status,
        String reason
) {
}
