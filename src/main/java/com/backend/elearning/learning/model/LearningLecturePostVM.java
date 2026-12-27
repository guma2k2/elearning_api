package com.backend.elearning.learning.model;

import jakarta.validation.constraints.Min;

/** {@code finished} is used only for a lecture without a video. */
public record LearningLecturePostVM(
        Long lectureId,

        @Min(value = 0, message = "watching_second must be at least 0")
        int watchingSecond,

        boolean finished) {}
