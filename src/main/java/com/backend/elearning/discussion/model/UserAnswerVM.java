package com.backend.elearning.discussion.model;

import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserGetVM;
import java.time.Instant;

public record UserAnswerVM(Long id, String content, Instant createdAt, Instant updatedAt, UserGetVM user) {

    public static final UserAnswerVM fromModel(UserAnswer userAnswer) {
        User user = userAnswer.getUser();
        UserGetVM userGetVM = UserGetVM.fromModel(user);
        return new UserAnswerVM(
                userAnswer.getId(),
                userAnswer.getContent(),
                userAnswer.getCreatedAt(),
                userAnswer.getUpdatedAt(),
                userGetVM);
    }
}
