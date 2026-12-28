package com.backend.elearning.review.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewStatusPostVM(
        @NotNull(message = "status must not be null") ReviewStatus status,

        @Size(max = 255, message = "reason must have at most 255 characters")
        String reason) {

    @AssertTrue(message = "reason must not be blank")
    public boolean isReasonGiven() {
        return status != ReviewStatus.UNPUBLISHED || (reason != null && !reason.isBlank());
    }
}
