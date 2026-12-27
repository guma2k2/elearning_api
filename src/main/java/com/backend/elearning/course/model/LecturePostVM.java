package com.backend.elearning.course.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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

        @Size(max = 255, message = "video must have at most 255 characters")
        String video,

        @NotNull(message = "section_id must not be null") Long sectionId) {

    /** Students could finish a video without a duration themselves. */
    @AssertTrue(message = "duration must be at least 1 for a lecture with a video")
    public boolean isVideoDurationGiven() {
        return video == null || video.isBlank() || duration > 0;
    }
}
