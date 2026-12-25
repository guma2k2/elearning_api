package com.backend.elearning.learning.service;

import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.learning.model.LearningCourseVM;
import java.util.List;

public interface LearningCourseService {
    List<LearningCourseVM> getByStudent();

    /** For enrolled students, the owner of the course and admins. */
    CourseLearningVm getCourseForLearning(String slug);

    void createLearningCourseForStudent(Long courseId);

    long countStudentByInstructorEmail(String email);

    long countStudentByCourseId(Long courseId);

    boolean existsByStudentAndCourse(String email, Long courseId);

    boolean existsByCourseId(Long courseId);
}
