package com.backend.elearning.learning.internal;
import com.backend.elearning.learning.model.LearningCourse;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.api.OrderCompletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class OrderCompletedEventListener {

    private final LearningCourseRepository learningCourseRepository;
    private final StudentService studentService;
    private final CourseService courseService;

    @ApplicationModuleListener
    public void on(OrderCompletedEvent event) {
        String email = event.studentEmail();
        if (email == null) {
            return;
        }
        Student student = studentService.findEntityByEmail(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));

        for (Long courseId : event.courseIds()) {
            Optional<LearningCourse> existing = learningCourseRepository.findByStudentAndCourse(email, courseId);
            if (existing.isEmpty()) {
                Course course = courseService.findEntityById(courseId)
                        .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
                LearningCourse learningCourse = LearningCourse.builder()
                        .student(student)
                        .course(course)
                        .build();
                learningCourseRepository.save(learningCourse);
            }
        }
    }
}
