package com.backend.elearning.course.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.Instant;

/** A course with the review details that only its owner and admins may see. */
public record StaffCourseVM(@JsonUnwrapped CourseVM course, Instant contentUpdatedAt, Instant reviewedAt) {

    public static StaffCourseVM fromModel(Course course, CourseVM courseVM) {
        return new StaffCourseVM(courseVM, course.getContentUpdatedAt(), course.getReviewedAt());
    }
}
