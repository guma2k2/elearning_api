package com.backend.elearning.learning.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.model.LearningCourse;
import com.backend.elearning.learning.model.LearningCourseVM;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewGetVM;
import com.backend.elearning.review.service.ReviewService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class LearningCourseServiceImpl implements LearningCourseService {

    private final ReviewService reviewService;

    private final CourseService courseService;

    private final LearningCourseRepository learningCourseRepository;
    private final LearningLectureRepository learningLectureRepository;
    private final LearningQuizRepository learningQuizRepository;
    private final StudentService studentService;
    private final EnrollmentLookup enrollmentLookup;

    public LearningCourseServiceImpl(
            ReviewService reviewService,
            CourseService courseService,
            LearningCourseRepository learningCourseRepository,
            LearningLectureRepository learningLectureRepository,
            LearningQuizRepository learningQuizRepository,
            StudentService studentService,
            EnrollmentLookup enrollmentLookup) {
        this.reviewService = reviewService;
        this.courseService = courseService;
        this.learningCourseRepository = learningCourseRepository;
        this.learningLectureRepository = learningLectureRepository;
        this.learningQuizRepository = learningQuizRepository;
        this.studentService = studentService;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Override
    public List<LearningCourseVM> getByStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<LearningCourse> learningCourses = learningCourseRepository.findByStudentEmail(email);
        Map<Long, CourseListGetVM> courses = courseService.getCourseListGetVMsByIds(learningCourses.stream()
                .map(learningCourse -> learningCourse.getCourse().getId())
                .toList());
        List<LearningCourseVM> learningCourseVMS = learningCourses.stream()
                .map(learningCourse -> {
                    Course course = learningCourse.getCourse();
                    Long courseId = course.getId();
                    Optional<Review> reviewOptional = reviewService.findByStudentAndCourse(email, courseId);
                    CourseListGetVM courseListGetVM = courses.get(courseId);
                    int totalCurriculumCourse = courseListGetVM.totalLectures();
                    Long learningLecture = learningLectureRepository.countByCourseAndStudent(email, courseId);
                    Long learningQuiz = learningQuizRepository.countByCourseAndStudent(email, courseId);
                    int percentFinished = totalCurriculumCourse == 0
                            ? 0
                            : (int) ((learningLecture + learningQuiz) * 100 / totalCurriculumCourse);
                    if (!reviewOptional.isPresent()) {
                        return new LearningCourseVM(learningCourse.getId(), null, courseListGetVM, percentFinished);
                    }
                    ReviewGetVM reviewGetVM = ReviewGetVM.fromModel(reviewOptional.get());
                    return new LearningCourseVM(learningCourse.getId(), reviewGetVM, courseListGetVM, percentFinished);
                })
                .toList();
        return learningCourseVMS;
    }

    @Override
    public CourseLearningVm getCourseForLearning(String slug) {
        Course course = courseService
                .findEntityBySlugWithSections(slug)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, slug));
        enrollmentLookup.requireCourseAccess(course);
        return courseService.getCourseBySlug(slug);
    }

    @Override
    @Transactional
    public void createLearningCourseForStudent(Long courseId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        log.info(email);
        // Locked before the check, so a payment that arrives now cannot enroll the student a second time.
        Student student = studentService.findEntityByEmailForUpdate(email).orElseThrow();
        if (!learningCourseRepository.existsByStudentEmailAndCourseId(email, courseId)) {
            Course course = courseService.getCourseOnSale(courseId);
            if (!course.isFree()) {
                throw new ApplicationException(ErrorCode.COURSE_NOT_FREE, courseId);
            }
            LearningCourse learningCourse =
                    LearningCourse.builder().student(student).course(course).build();
            learningCourseRepository.save(learningCourse);
        }
    }

    @Override
    public long countStudentByInstructorEmail(String email) {
        return learningCourseRepository.countStudentByInstructorEmail(email);
    }

    @Override
    public long countStudentByCourseId(Long courseId) {
        return learningCourseRepository.countStudentByCourseId(courseId);
    }

    @Override
    public boolean existsByStudentAndCourse(String email, Long courseId) {
        return learningCourseRepository.existsByStudentEmailAndCourseId(email, courseId);
    }

    @Override
    public boolean existsByCourseId(Long courseId) {
        return !learningCourseRepository.findByCourseId(courseId).isEmpty();
    }
}
