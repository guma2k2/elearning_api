package com.backend.elearning.classroom.model;

import jakarta.validation.constraints.NotNull;

public record ReviewClassroomPostVM(Long classroomId,
                                    String content,
                                    @NotNull(message = "rating star must not be null")
                                    Integer ratingStar
) {
}
