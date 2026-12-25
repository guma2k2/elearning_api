package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.ERole;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DiscussionAccess {

    /** Also checks the author's role, because student and staff accounts can share an email. */
    static void requireAuthorOrAdmin(String authorEmail, ERole authorRole) {
        if (SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
            return;
        }
        if (!SecurityUtils.currentUserHasAuthority(authorRole.name())) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        SecurityUtils.requireCurrentUser(authorEmail);
    }
}
