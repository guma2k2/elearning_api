package com.backend.elearning.review.model;

import java.util.List;

public record PageableDataReview<T>(
        int pageNumber,
        int pageSize,
        int totalPages,
        long totalElements,
        List<T> content,
        int percentFiveStar,
        int percentFourStar,
        int percentThreeStar,
        int percentTwoStar,
        int percentOneStar
) {
}
