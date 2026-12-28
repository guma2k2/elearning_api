package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuestionLecturePostVM(
        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 255, message = "{validation.title.max_length}")
        String title,

        @Size(max = 5000, message = "{validation.description.max_length}")
        String description,

        @NotNull(message = "{validation.lecture_id.not_null}")
        Long lectureId) {}
