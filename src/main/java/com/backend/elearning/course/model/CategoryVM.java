package com.backend.elearning.course.model;

import java.time.Instant;

public record CategoryVM(
        int id,
        String name,
        String description,
        boolean isPublish,
        Instant createdAt,
        Instant updatedAt,
        int parentId) {
    public static CategoryVM fromModel(Category category) {
        Category parent = category.getParent();
        int parentId = parent != null ? parent.getId() : -1;

        return new CategoryVM(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.isPublish(),
                category.getCreatedAt(),
                category.getUpdatedAt(),
                parentId);
    }
}
