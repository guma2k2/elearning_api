package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.discussion.api.AnswerCreatedEvent;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.service.StudentAnswerService;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentAnswerServiceImpl implements StudentAnswerService {

    private final StudentAnswerRepo studentAnswerRepo;

    private final StudentService studentService;
    private final QuestionLectureRepo questionLectureRepo;
    private final EnrollmentLookup enrollmentLookup;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher eventPublisher;

    public StudentAnswerServiceImpl(
            StudentAnswerRepo studentAnswerRepo,
            StudentService studentService,
            QuestionLectureRepo questionLectureRepo,
            EnrollmentLookup enrollmentLookup,
            RateLimiter rateLimiter,
            ApplicationEventPublisher eventPublisher) {
        this.studentAnswerRepo = studentAnswerRepo;
        this.studentService = studentService;
        this.questionLectureRepo = questionLectureRepo;
        this.enrollmentLookup = enrollmentLookup;
        this.rateLimiter = rateLimiter;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public AnswerLecture create(StudentAnswerPostVM studentAnswerPostVM) {
        QuestionLecture questionLecture = questionLectureRepo
                .findByIdForUpdate(studentAnswerPostVM.questionLectureId())
                .orElseThrow(() -> new ApplicationException(
                        ErrorCode.QUESTION_LECTURE_NOT_FOUND, studentAnswerPostVM.questionLectureId()));
        requireEnrolled(questionLecture);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        rateLimiter.consume(RateLimitRule.STUDENT_ANSWER, student.getId().toString());
        StudentAnswer studentAnswer = StudentAnswer.builder()
                .content(studentAnswerPostVM.content())
                .student(student)
                .questionLecture(questionLecture)
                .build();

        StudentAnswer savedStudentAnswer = studentAnswerRepo.saveAndFlush(studentAnswer);
        eventPublisher.publishEvent(new AnswerCreatedEvent(AccountType.STUDENT, savedStudentAnswer.getId()));
        return AnswerLecture.fromModelStudent(savedStudentAnswer);
    }

    @Override
    @Transactional
    public AnswerLecture update(AnswerPutVM answerPutVM, Long studentAnswerId) {
        StudentAnswer studentAnswer = studentAnswerRepo
                .findById(studentAnswerId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ANSWER_NOT_FOUND, studentAnswerId));
        SecurityUtils.requireCurrentUser(studentAnswer.getStudent().getEmail());
        requireEnrolled(studentAnswer.getQuestionLecture());
        studentAnswer.setContent(answerPutVM.content());
        StudentAnswer savedStudentAnswer = studentAnswerRepo.saveAndFlush(studentAnswer);
        return AnswerLecture.fromModelStudent(savedStudentAnswer);
    }

    @Override
    @Transactional
    public void delete(Long answerLectureId) {
        studentAnswerRepo.findById(answerLectureId).ifPresent(studentAnswer -> {
            DiscussionAccess.requireAuthorOrAdmin(studentAnswer.getStudent().getEmail(), ERole.ROLE_STUDENT);
            studentAnswerRepo.delete(studentAnswer);
        });
    }

    private void requireEnrolled(QuestionLecture questionLecture) {
        enrollmentLookup.requireEnrolled(
                questionLecture.getLecture().getSection().getCourse().getId());
    }
}
