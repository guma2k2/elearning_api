package com.backend.elearning.course.api;

public enum CourseReviewResult {
    APPROVED,
    REFUSED,
    /** The course was published before. */
    TAKEN_DOWN
}
