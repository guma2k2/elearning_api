package com.backend.elearning.identity.internal;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.User;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** The logged-in staff user. Only for endpoints that students cannot reach. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CurrentStaff {

    public static Long id() {
        return ((User) SecurityUtils.currentAccount()).getId();
    }
}
