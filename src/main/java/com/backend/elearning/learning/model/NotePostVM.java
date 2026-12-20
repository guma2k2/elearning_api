package com.backend.elearning.learning.model;

public record NotePostVM(
        Long id,
        String content,
        int second,
        Long lectureId
) {
}
