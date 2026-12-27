package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The question of an answer never changes, so a question_lecture_id is ignored. */
public record AnswerPutVM(
        @NotBlank(message = "content must not be blank")
        @Size(max = 5000, message = "content must have at most 5000 characters")
        String content) {}
