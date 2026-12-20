package com.backend.elearning.classroom.model;

public record MeetingPostVM (
        String code,
        String startTime,
        String endTime,
        Long classroomId
) {
}
