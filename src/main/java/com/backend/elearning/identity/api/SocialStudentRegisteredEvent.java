package com.backend.elearning.identity.api;

import com.backend.elearning.identity.model.OauthProvider;

/** Carries no password, because published events are stored in the database. */
public record SocialStudentRegisteredEvent(Long studentId, OauthProvider provider) {
}
