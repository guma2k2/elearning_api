package com.backend.elearning.learning.model;

import jakarta.validation.constraints.Min;

/** {@code finished} is used only for a lecture without a video. */
public record LearningLecturePostVM(
        Long lectureId,

        @Min(value = 0, message = "{validation.watching_second.min}")
        int watchingSecond,

        boolean finished) {}
