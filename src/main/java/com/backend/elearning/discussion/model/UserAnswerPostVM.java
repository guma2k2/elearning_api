package com.backend.elearning.discussion.model;

public record UserAnswerPostVM(
        Long id,
        String content,
        Long questionLectureId
) {
}
