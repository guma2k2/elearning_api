package com.backend.elearning.common.security;

import java.util.UUID;
import org.springframework.security.core.userdetails.UserDetails;

/** The logins that tokens belong to. Implemented by the identity module, which common must not depend on. */
public interface TokenSessions {

    /** Records the use and returns true, or returns false if the session is not active or not the account's own. */
    boolean use(UUID sessionId, UserDetails account);

    /** Does nothing if the session is unknown or already ended. */
    void end(UUID sessionId);
}
