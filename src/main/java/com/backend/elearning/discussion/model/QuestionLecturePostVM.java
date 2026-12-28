package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuestionLecturePostVM(
        @NotBlank(message = "title must not be blank")
        @Size(max = 255, message = "title must have at most 255 characters")
        String title,

        @Size(max = 5000, message = "description must have at most 5000 characters")
        String description,

        @NotNull(message = "lecture id must not be null") Long lectureId) {}
