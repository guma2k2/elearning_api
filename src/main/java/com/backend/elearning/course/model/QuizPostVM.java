package com.backend.elearning.course.model;

public record QuizPostVM (
        Long id,
        String title,
        float number,
        String description,
        Long sectionId
) {
}
