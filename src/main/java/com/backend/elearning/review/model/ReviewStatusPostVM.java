package com.backend.elearning.review.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewStatusPostVM(
        @NotNull(message = "{validation.status.not_null}") ReviewStatus status,

        @Size(max = 255, message = "{validation.reason.max_length}")
        String reason) {

    @AssertTrue(message = "{validation.reason.not_blank}")
    public boolean isReasonGiven() {
        return status != ReviewStatus.UNPUBLISHED || (reason != null && !reason.isBlank());
    }
}
