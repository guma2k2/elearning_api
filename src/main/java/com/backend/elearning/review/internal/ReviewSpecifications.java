package com.backend.elearning.review.internal;

import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import org.springframework.data.jpa.domain.Specification;

public class ReviewSpecifications {

    public static Specification<Review> contentContains(String content) {
        return (root, query, cb) -> cb.like(cb.lower(root.get("content")), "%" + content.toLowerCase() + "%");
    }

    public static Specification<Review> hasStatus(ReviewStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }
}
