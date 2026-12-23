package com.backend.elearning.learning.service;

import com.backend.elearning.learning.model.LearningCourseVM;
import java.util.List;

public interface LearningCourseService {
    List<LearningCourseVM> getByStudent();

    void createLearningCourseForStudent(Long courseId);

    long countStudentByInstructorEmail(String email);

    long countStudentByCourseId(Long courseId);

    boolean existsByStudentAndCourse(String email, Long courseId);

    boolean existsByCourseId(Long courseId);
}
