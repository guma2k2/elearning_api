package com.backend.elearning.course.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record LecturePostVM(
        Long id,

        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 80, message = "{validation.title.max_length}")
        String title,

        float number,

        @Size(max = 20_000, message = "{validation.lecture_details.max_length}")
        String lectureDetails,

        @Min(value = 0, message = "{validation.duration.min}")
        int duration,

        UUID video,

        @NotNull(message = "{validation.section_id.not_null}")
        Long sectionId) {

    /** Students could finish a video without a duration themselves. */
    @AssertTrue(message = "{validation.duration.with_video}")
    public boolean isVideoDurationGiven() {
        return video == null || duration > 0;
    }
}
