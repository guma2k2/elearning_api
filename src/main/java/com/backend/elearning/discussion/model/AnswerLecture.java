package com.backend.elearning.discussion.model;

import java.time.Instant;

public record AnswerLecture(Long id, String content, Instant createdAt, Instant updatedAt, DiscussionAuthor user) {

    public static final AnswerLecture fromModelStudent(StudentAnswer studentAnswer) {
        return new AnswerLecture(
                studentAnswer.getId(),
                studentAnswer.getContent(),
                studentAnswer.getCreatedAt(),
                studentAnswer.getUpdatedAt(),
                DiscussionAuthor.from(studentAnswer.getStudent()));
    }

    public static final AnswerLecture fromModelUser(UserAnswer userAnswer) {
        return new AnswerLecture(
                userAnswer.getId(),
                userAnswer.getContent(),
                userAnswer.getCreatedAt(),
                userAnswer.getUpdatedAt(),
                DiscussionAuthor.from(userAnswer.getUser()));
    }
}
