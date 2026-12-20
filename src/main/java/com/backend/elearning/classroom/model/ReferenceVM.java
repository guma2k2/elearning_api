package com.backend.elearning.classroom.model;

public record  ReferenceVM (
    Long id,
    String description
) {

    public static ReferenceVM fromModel(Reference reference) {
        return new ReferenceVM(reference.getId(), reference.getDescription());
    }
}
