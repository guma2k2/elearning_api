package com.backend.elearning.course.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record LecturePostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 80, message = "title must have at most 80 characters")
        String title,

        float number,

        @Size(max = 20_000, message = "lecture_details must have at most 20000 characters")
        String lectureDetails,

        @Min(value = 0, message = "duration must be at least 0")
        int duration,

        UUID video,

        @NotNull(message = "section_id must not be null") Long sectionId) {

    /** Students could finish a video without a duration themselves. */
    @AssertTrue(message = "duration must be at least 1 for a lecture with a video")
    public boolean isVideoDurationGiven() {
        return video == null || duration > 0;
    }
}
