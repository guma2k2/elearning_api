package com.backend.elearning.discussion.model;

public record QuestionLecturePostVM (
        String title,
        String description,
        Long lectureId
) {
}
