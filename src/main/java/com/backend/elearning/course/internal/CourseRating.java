package com.backend.elearning.course.internal;

/** Approved reviews only. The average is rounded to 1 decimal. */
public record CourseRating(Long courseId, double average, long count) {

    static final CourseRating NONE = new CourseRating(null, 0, 0);
}
