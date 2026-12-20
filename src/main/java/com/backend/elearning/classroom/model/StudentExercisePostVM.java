package com.backend.elearning.classroom.model;

public record StudentExercisePostVM(
        Boolean submitted,
        Long exerciseId,
        String fileName,
        String fileUrl
) {
}
