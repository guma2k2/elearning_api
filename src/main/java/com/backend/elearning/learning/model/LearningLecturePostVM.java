package com.backend.elearning.learning.model;

public record LearningLecturePostVM(
        Long lectureId,
        int watchingSecond,
        boolean finished
) {
}
