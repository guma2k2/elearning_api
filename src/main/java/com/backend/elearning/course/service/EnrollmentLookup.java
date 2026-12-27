package com.backend.elearning.course.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.ERole;
import java.util.Collection;
import java.util.Set;

/**
 * Implemented by the learning module, which owns enrollments. It is declared here because modules that learning depends
 * on, such as review and order, cannot call learning.
 */
public interface EnrollmentLookup {

    boolean isEnrolled(String studentEmail, Long courseId);

    /** Returns the given courses that the student is enrolled in. */
    Set<Long> findEnrolledCourseIds(String studentEmail, Collection<Long> courseIds);

    /** Refuses staff accounts, and students who are not enrolled in the course. */
    default void requireEnrolled(Long courseId) {
        if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_STUDENT.name())) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        if (!isEnrolled(SecurityUtils.currentUserEmail(), courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_ENROLLED, courseId);
        }
    }

    /** Keeps a student from buying a course twice. */
    default void requireNotEnrolled(Long courseId) {
        if (isEnrolled(SecurityUtils.currentUserEmail(), courseId)) {
            throw new ApplicationException(ErrorCode.COURSE_ALREADY_ENROLLED, courseId);
        }
    }

    /** Lets enrolled students, the owner of the course and admins through. */
    default void requireCourseAccess(Course course) {
        if (SecurityUtils.currentUserHasAuthority(ERole.ROLE_STUDENT.name())) {
            requireEnrolled(course.getId());
        } else {
            CourseAccess.requireOwnerOrAdmin(course);
        }
    }
}
