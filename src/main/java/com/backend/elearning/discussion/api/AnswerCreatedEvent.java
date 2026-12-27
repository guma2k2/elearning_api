package com.backend.elearning.discussion.api;

import com.backend.elearning.identity.model.AccountType;

/** The author's type decides whether the id is one of a student answer or of a staff answer. */
public record AnswerCreatedEvent(AccountType authorType, Long answerId) {}
