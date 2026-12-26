package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.service.CourseAccess;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change to a course or its content starts here, so that all of them check access and the review status, and run one
 * after the other.
 *
 * <p>Call it before loading the course or its content. Hibernate does not refresh what is already loaded, so the caller
 * would continue with data from before the lock.
 */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(propagation = Propagation.MANDATORY)
public class CourseEdits {

    CourseRepository courseRepository;

    /** Locks the course for a change to its sections, lectures, quizzes or questions, and records the edit. */
    public Course startContentEdit(Long courseId) {
        Course course = startCourseEdit(courseId);
        // A query, because saving the entity would also change the public updated_at of the course.
        courseRepository.updateContentUpdatedAt(courseId, now());
        return course;
    }

    /** Locks the course for a change to its own fields. The caller sets contentUpdatedAt. */
    public Course startCourseEdit(Long courseId) {
        Course course = lock(courseId);
        CourseAccess.requireOwnerOrAdmin(course);
        if (course.getStatus() == CourseStatus.UNDER_REVIEW) {
            throw new ApplicationException(ErrorCode.COURSE_UNDER_REVIEW, courseId);
        }
        return course;
    }

    public Course lock(Long courseId) {
        return courseRepository
                .findByIdForUpdate(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
    }

    /**
     * Read it only while the course is locked, so that edits and reviews get times in the order they ran. PostgreSQL
     * stores microseconds, and the value in a response must equal the stored one.
     */
    static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
