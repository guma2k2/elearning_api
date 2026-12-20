package com.backend.elearning.classroom.model;

public record ExercisePostVM(
        String title,
        String description,
        String deadline,
        Long classroomId
) {
}
