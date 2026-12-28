package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The lecture of a question never changes, so a lecture_id is ignored. */
public record QuestionLecturePutVM(
        @NotBlank(message = "title must not be blank")
        @Size(max = 255, message = "title must have at most 255 characters")
        String title,

        @Size(max = 5000, message = "description must have at most 5000 characters")
        String description) {}
