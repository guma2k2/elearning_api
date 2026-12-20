package com.backend.elearning.course.model;

public record CourseStatusPostVM(
        CourseStatus status,
        String reason
) {
}
