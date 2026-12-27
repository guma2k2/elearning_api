package com.backend.elearning.learning.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.RequiredItems;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.model.Certificate;
import com.backend.elearning.learning.model.CertificateStatus;
import com.backend.elearning.learning.model.LearningCourse;
import com.backend.elearning.learning.model.LearningCourseVM;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.review.model.ReviewGetVM;
import com.backend.elearning.review.service.ReviewService;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningCourseServiceImpl implements LearningCourseService {
    /** The latest activity first. Enrollments from before spec 014 have no date. */
    private static final Comparator<Enrollment> LATEST_FIRST = Comparator.comparing(
                    Enrollment::lastActivity, Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder()))
            .thenComparing(
                    enrollment -> enrollment.entity().getEnrolledAt(), Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(enrollment -> enrollment.entity().getId())
            .reversed();

    ReviewService reviewService;
    CourseService courseService;
    LearningCourseRepository learningCourseRepository;
    CourseProgressReader courseProgressReader;
    CertificateRepository certificateRepository;
    LearningScreen learningScreen;
    StudentService studentService;
    EnrollmentLookup enrollmentLookup;
    VietnamClock clock;

    @Override
    @Transactional(readOnly = true)
    public List<LearningCourseVM> getByStudent() {
        String email = SecurityUtils.currentUserEmail();
        List<Enrollment> enrollments = learningCourseRepository.findByStudentEmail(email).stream()
                .map(entity -> new Enrollment(
                        entity,
                        courseProgressReader.read(email, entity.getCourse().getId())))
                .sorted(LATEST_FIRST)
                .toList();
        Map<Long, CourseListGetVM> courses = courseService.getCourseListGetVMsByIds(
                enrollments.stream().map(Enrollment::courseId).toList());
        Map<Long, Certificate> certificates =
                certificateRepository.findByStudentEmailOrderByIssuedAtDescIdDesc(email).stream()
                        .collect(Collectors.toMap(
                                certificate -> certificate.getCourse().getId(), Function.identity()));
        return enrollments.stream()
                .map(enrollment -> toVM(
                        enrollment,
                        email,
                        courses.get(enrollment.courseId()),
                        Optional.ofNullable(certificates.get(enrollment.courseId()))))
                .toList();
    }

    private LearningCourseVM toVM(
            Enrollment enrollment, String email, CourseListGetVM course, Optional<Certificate> certificate) {
        RequiredItems required = courseService.getRequiredItems(enrollment.courseId());
        CertificateStatus status = certificate
                .map(issued -> issued.isRevoked() ? CertificateStatus.REVOKED : CertificateStatus.ISSUED)
                .orElseGet(() -> statusWithoutCertificate(enrollment.progress(), required));
        return new LearningCourseVM(
                enrollment.entity().getId(),
                reviewService
                        .findByStudentAndCourse(email, enrollment.courseId())
                        .map(ReviewGetVM::fromModel)
                        .orElse(null),
                course,
                enrollment.progress().percentFinished(required),
                enrollment.entity().getEnrolledAt(),
                status,
                status == CertificateStatus.ISSUED
                        ? certificate.map(Certificate::getCode).orElse(null)
                        : null);
    }

    private static CertificateStatus statusWithoutCertificate(CourseProgress progress, RequiredItems required) {
        if (required.quizIds().isEmpty()) {
            return CertificateStatus.NOT_AVAILABLE;
        }
        return progress.countUnfinished(required) == 0 ? CertificateStatus.READY : CertificateStatus.IN_PROGRESS;
    }

    private record Enrollment(LearningCourse entity, CourseProgress progress) {
        Long courseId() {
            return entity.getCourse().getId();
        }

        LocalDateTime lastActivity() {
            return progress.lastActivity().orElse(entity.getEnrolledAt());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CourseLearningVm getCourseForLearning(String slug) {
        Course course = courseService
                .findEntityBySlugWithSections(slug)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, slug));
        enrollmentLookup.requireCourseAccess(course);
        CourseLearningVm content = courseService.getCourseBySlug(slug);
        return SecurityUtils.currentUserHasAuthority(ERole.ROLE_STUDENT.name())
                ? learningScreen.withProgress(content, SecurityUtils.currentUserEmail())
                : content;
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
            LearningCourse learningCourse = LearningCourse.builder()
                    .student(student)
                    .course(course)
                    .enrolledAt(clock.now())
                    .build();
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
