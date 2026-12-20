package com.backend.elearning.classroom.model;

public record ClassroomPostVM(
        String name,
        String description,
        String image,
        Long courseId
) {
}
