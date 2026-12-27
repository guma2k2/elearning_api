package com.backend.elearning.course.api;

import java.util.UUID;

/** An admin decided about a course. The id is a new one for each decision, because a course can have several. */
public record CourseReviewedEvent(UUID reviewId, Long courseId, CourseReviewResult result, Long reviewerId) {}
