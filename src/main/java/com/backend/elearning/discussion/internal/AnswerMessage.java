package com.backend.elearning.discussion.internal;

import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.identity.model.UserGetVM;

/** An answer as everyone who listens to the question sees it: like {@link AnswerLecture}, but without the email. */
record AnswerMessage(Long id, String content, String createdAt, String updatedAt, Author user) {

    static AnswerMessage from(AnswerLecture answer) {
        return new AnswerMessage(
                answer.id(), answer.content(), answer.createdAt(), answer.updatedAt(), Author.from(answer.user()));
    }

    record Author(Long id, String firstName, String lastName, String photo, String role) {

        private static Author from(UserGetVM user) {
            return new Author(user.id(), user.firstName(), user.lastName(), user.photo(), user.role());
        }
    }
}
