package com.backend.elearning.course.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.ERole;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CourseAccess {

    /** Refuses students, even with the owner's email, because student and staff accounts can share one. */
    public static void requireOwnerOrAdmin(Course course) {
        if (SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
            return;
        }
        requireOwner(course);
    }

    public static void requireOwner(Course course) {
        if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())
                && !SecurityUtils.currentUserHasAuthority(ERole.ROLE_INSTRUCTOR.name())) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        SecurityUtils.requireCurrentUser(course.getUser().getEmail());
    }
}
