package com.backend.elearning.discussion.service;

import com.backend.elearning.discussion.api.DiscussionPost;
import com.backend.elearning.identity.model.AccountType;
import java.util.Optional;

/** Reads questions and answers for other modules, without an access check. Empty when the post was deleted. */
public interface DiscussionPostService {

    Optional<DiscussionPost> findQuestion(Long questionId);

    /** The author's type decides whether the id is one of a student answer or of a staff answer. */
    Optional<DiscussionPost> findAnswer(AccountType authorType, Long answerId);
}
