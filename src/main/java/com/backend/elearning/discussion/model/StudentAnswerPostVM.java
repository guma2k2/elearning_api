package com.backend.elearning.discussion.model;

public record StudentAnswerPostVM(
        Long id,
        String content,
        Long questionLectureId
) {
}
