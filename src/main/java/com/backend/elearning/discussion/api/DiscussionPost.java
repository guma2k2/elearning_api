package com.backend.elearning.discussion.api;

import com.backend.elearning.identity.model.AccountRef;
import org.jspecify.annotations.Nullable;

/** A question or an answer, with where it was written. */
public record DiscussionPost(
        Long courseId,
        String courseTitle,
        String courseSlug,
        @Nullable Long courseOwnerId,
        Long lectureId,
        String lectureTitle,
        Long questionId,
        String questionTitle,
        Long askedById,
        AccountRef author,
        @Nullable String authorName,
        @Nullable String text) {}
