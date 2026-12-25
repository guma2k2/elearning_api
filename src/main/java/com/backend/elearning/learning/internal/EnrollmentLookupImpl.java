package com.backend.elearning.learning.internal;

import com.backend.elearning.course.service.EnrollmentLookup;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EnrollmentLookupImpl implements EnrollmentLookup {

    LearningCourseRepository learningCourseRepository;

    @Override
    public boolean isEnrolled(String studentEmail, Long courseId) {
        return learningCourseRepository.existsByStudentEmailAndCourseId(studentEmail, courseId);
    }
}
