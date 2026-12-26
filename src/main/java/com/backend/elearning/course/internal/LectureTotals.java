package com.backend.elearning.course.internal;

public record LectureTotals(Long courseId, long count, long seconds) {

    static final LectureTotals NONE = new LectureTotals(null, 0, 0);
}
