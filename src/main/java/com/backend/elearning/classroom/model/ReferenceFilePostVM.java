package com.backend.elearning.classroom.model;

public record ReferenceFilePostVM(
        String fileName,
        String fileUrl,
        Long referenceId
) {
}
