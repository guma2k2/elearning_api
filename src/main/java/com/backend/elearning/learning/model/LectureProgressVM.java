package com.backend.elearning.learning.model;

public record LectureProgressVM(boolean finished, int watchingSecond, int watchedSecond) {
    public static LectureProgressVM fromModel(LearningLecture progress) {
        return new LectureProgressVM(progress.isFinished(), progress.getWatchingSecond(), progress.getWatchedSecond());
    }
}
