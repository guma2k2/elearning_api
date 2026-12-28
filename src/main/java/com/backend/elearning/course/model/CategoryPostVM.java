package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryPostVM(
        Integer id,

        @NotBlank(message = "{validation.name.not_blank}") @Size(max = 40, message = "{validation.name.max_length}")
        String name,

        @Size(max = 255, message = "{validation.description.max_length}")
        String description,

        boolean isPublish,
        Integer parentId) {

    public CategoryPostVM {
        // Before the validation, so that surrounding spaces do not count.
        name = name == null ? null : name.strip();
    }
}
