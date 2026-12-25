package com.backend.elearning.common.security;

import org.springframework.security.core.userdetails.UserDetails;

/** A user whose tokens carry a stamp. A token with a different stamp is no longer accepted. */
public interface TokenStampedUser extends UserDetails {

    String getTokenStamp();
}
