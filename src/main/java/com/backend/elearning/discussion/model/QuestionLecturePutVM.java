package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The lecture of a question never changes, so a lecture_id is ignored. */
public record QuestionLecturePutVM(
        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 255, message = "{validation.title.max_length}")
        String title,

        @Size(max = 5000, message = "{validation.description.max_length}")
        String description) {}
