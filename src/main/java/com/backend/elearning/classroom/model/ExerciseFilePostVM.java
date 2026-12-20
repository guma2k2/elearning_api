package com.backend.elearning.classroom.model;

public record ExerciseFilePostVM(
        String fileName,
        String fileUrl,
        Long exerciseId
) {
}
