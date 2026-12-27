package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.RequiredItems;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.learning.internal.CertificateCodes;
import com.backend.elearning.learning.internal.CertificateRepository;
import com.backend.elearning.learning.internal.CourseProgressReader;
import com.backend.elearning.learning.model.Certificate;
import com.backend.elearning.learning.model.CertificateVM;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CertificateService {
    CertificateRepository certificateRepository;
    CertificateCodes certificateCodes;
    CourseProgressReader courseProgressReader;
    CourseService courseService;
    StudentService studentService;
    UserService userService;
    EnrollmentLookup enrollmentLookup;
    VietnamClock clock;

    /** Returns the existing certificate when the student already has one. */
    @Transactional
    public CertificateVM issue(Long courseId) {
        enrollmentLookup.requireEnrolled(courseId);
        String email = SecurityUtils.currentUserEmail();
        // Locked before the check, so two requests at the same time get the same certificate.
        Student student = studentService
                .findEntityByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));
        Optional<Certificate> existing = certificateRepository.findByStudentIdAndCourseId(student.getId(), courseId);
        if (existing.isPresent()) {
            if (existing.get().isRevoked()) {
                throw new ApplicationException(ErrorCode.CERTIFICATE_REVOKED, courseId);
            }
            return CertificateVM.fromModel(existing.get());
        }
        requireFinished(email, courseId);
        if (isBlank(student.getFirstName()) || isBlank(student.getLastName())) {
            throw new ApplicationException(ErrorCode.STUDENT_NAME_REQUIRED);
        }
        Course course = courseService
                .findEntityById(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
        User instructor = course.getUser();
        return CertificateVM.fromModel(certificateRepository.save(Certificate.builder()
                .code(certificateCodes.create())
                .student(student)
                .course(course)
                .studentName(student.getFirstName() + " " + student.getLastName())
                .courseTitle(course.getTitle())
                .instructorName(instructor.getFirstName() + " " + instructor.getLastName())
                .issuedAt(clock.now())
                .build()));
    }

    private void requireFinished(String email, Long courseId) {
        RequiredItems required = courseService.getRequiredItems(courseId);
        if (required.quizIds().isEmpty()) {
            throw new ApplicationException(ErrorCode.CERTIFICATE_NOT_AVAILABLE, courseId);
        }
        long unfinished = courseProgressReader.read(email, courseId).countUnfinished(required);
        if (unfinished > 0) {
            throw new ApplicationException(ErrorCode.CERTIFICATE_NOT_READY, unfinished, courseId);
        }
    }

    private static boolean isBlank(String name) {
        return name == null || name.isBlank();
    }

    @Transactional(readOnly = true)
    public List<CertificateVM> getOwn() {
        return certificateRepository
                .findByStudentEmailOrderByIssuedAtDescIdDesc(SecurityUtils.currentUserEmail())
                .stream()
                .map(CertificateVM::fromModel)
                .toList();
    }

    @Transactional(readOnly = true)
    public CertificateVM verify(String code) {
        return certificateRepository
                .findByCode(code)
                .map(CertificateVM::fromModel)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CERTIFICATE_NOT_FOUND, code));
    }

    /** Revoking again keeps the details of the first time. */
    @Transactional
    public void revoke(String code, String reason) {
        Certificate certificate = certificateRepository
                .findByCodeForUpdate(code)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CERTIFICATE_NOT_FOUND, code));
        if (!certificate.isRevoked()) {
            User admin = userService.getByEmail(SecurityUtils.currentUserEmail());
            certificate.revoke(clock.now(), admin.getId(), reason);
        }
    }
}
