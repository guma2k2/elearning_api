package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotEmpty;

public record CategoryPostVM(
        Integer id,
        @NotEmpty(message = "{validation.name.not_empty}") String name,
        String description,
        boolean isPublish,
        Integer parentId) {}
