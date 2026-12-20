package com.backend.elearning.course.model;

import com.backend.elearning.common.util.DateTimeUtils;

public record CategoryVM(int id,
                         String name,
                         String description,
                         boolean isPublish,
                         String createdAt,
                         String updatedAt,
                         int parentId
) {
    public static CategoryVM fromModel(Category category) {
        Category parent  = category.getParent();
        int parentId = parent != null ? parent.getId() : -1;
        String createdAt = category.getCreatedAt() != null ?
                DateTimeUtils.convertLocalDateTimeToString(category.getCreatedAt()) : "";
        String updatedAt = category.getUpdatedAt() != null ?
                DateTimeUtils.convertLocalDateTimeToString(category.getUpdatedAt()) : "";

        return new CategoryVM(category.getId(), category.getName(), category.getDescription(), category.isPublish(),
                createdAt,
                updatedAt
                , parentId);
    }
}
