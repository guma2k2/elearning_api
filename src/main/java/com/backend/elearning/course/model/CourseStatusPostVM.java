package com.backend.elearning.course.model;

import com.backend.elearning.common.validation.UtcInstantDeserializer;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import tools.jackson.databind.annotation.JsonDeserialize;

/** contentUpdatedAt is the version that the admin reviewed. It is checked only for PUBLISHED. */
public record CourseStatusPostVM(
        @NotNull(message = "{validation.status.not_null}") CourseStatus status,

        @Size(max = 255, message = "{validation.reason.max_length}")
        String reason,

        @JsonDeserialize(using = UtcInstantDeserializer.class)
        Instant contentUpdatedAt) {

    @AssertTrue(message = "{validation.reason.not_blank}")
    public boolean isReasonGiven() {
        return status != CourseStatus.UNPUBLISHED || (reason != null && !reason.isBlank());
    }
}
