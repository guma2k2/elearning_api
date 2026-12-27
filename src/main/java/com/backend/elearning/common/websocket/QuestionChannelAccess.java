package com.backend.elearning.common.websocket;

/** Implemented by the discussion module, which common must not depend on. */
public interface QuestionChannelAccess {

    /** Refuses an unknown question, and an account in the security context without access to its course. */
    void requireAccess(Long questionId);
}
