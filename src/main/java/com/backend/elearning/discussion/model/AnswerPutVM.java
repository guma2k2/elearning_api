package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The question of an answer never changes, so a question_lecture_id is ignored. */
public record AnswerPutVM(
        @NotBlank(message = "{validation.content.not_blank}")
        @Size(max = 5000, message = "{validation.content.max_length}")
        String content) {}
