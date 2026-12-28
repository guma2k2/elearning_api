package com.backend.elearning.discussion.model;

import com.backend.elearning.common.util.DateTimeUtils;

public record AnswerLecture(Long id, String content, String createdAt, String updatedAt, DiscussionAuthor user) {

    public static final AnswerLecture fromModelStudent(StudentAnswer studentAnswer) {
        String createdAt = studentAnswer.getCreatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(studentAnswer.getCreatedAt())
                : "";
        String updatedAt = studentAnswer.getUpdatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(studentAnswer.getUpdatedAt())
                : "";
        return new AnswerLecture(
                studentAnswer.getId(),
                studentAnswer.getContent(),
                createdAt,
                updatedAt,
                DiscussionAuthor.from(studentAnswer.getStudent()));
    }

    public static final AnswerLecture fromModelUser(UserAnswer userAnswer) {
        String createdAt = userAnswer.getCreatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(userAnswer.getCreatedAt())
                : "";
        String updatedAt = userAnswer.getUpdatedAt() != null
                ? DateTimeUtils.convertLocalDateTimeToString(userAnswer.getUpdatedAt())
                : "";
        return new AnswerLecture(
                userAnswer.getId(),
                userAnswer.getContent(),
                createdAt,
                updatedAt,
                DiscussionAuthor.from(userAnswer.getUser()));
    }
}
