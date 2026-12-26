package com.backend.elearning.course.internal;

public record QuizTotals(Long courseId, long count) {

    static final QuizTotals NONE = new QuizTotals(null, 0);
}
