package com.backend.elearning.learning.internal;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LearningConstant {

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Video {
        public static final int FINISHED_PERCENT = 90;
        public static final int MAX_PLAYBACK_SPEED = 2;
        /** The most that one save can add, so that a long break does not count as watching. */
        public static final int MAX_SECONDS_PER_SAVE = 120;
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Quizzes {
        public static final int PASSING_PERCENT = 80;
    }
}
