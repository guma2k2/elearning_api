package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.discussion.api.QuestionCreatedEvent;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureGetVM;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.QuestionLectureVM;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.discussion.service.QuestionLectureService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class QuestionLectureServiceImpl implements QuestionLectureService {

    private final QuestionLectureRepo questionLectureRepo;
    private final StudentService studentService;
    private final LectureService lectureService;

    private final UserAnswerRepo userAnswerRepo;
    private final StudentAnswerRepo studentAnswerRepo;

    private final CourseService courseService;
    private final SectionService sectionService;
    private final EnrollmentLookup enrollmentLookup;
    private final ApplicationEventPublisher eventPublisher;

    public QuestionLectureServiceImpl(
            QuestionLectureRepo questionLectureRepo,
            StudentService studentService,
            LectureService lectureService,
            UserAnswerRepo userAnswerRepo,
            StudentAnswerRepo studentAnswerRepo,
            CourseService courseService,
            SectionService sectionService,
            EnrollmentLookup enrollmentLookup,
            ApplicationEventPublisher eventPublisher) {
        this.questionLectureRepo = questionLectureRepo;
        this.studentService = studentService;
        this.lectureService = lectureService;
        this.userAnswerRepo = userAnswerRepo;
        this.studentAnswerRepo = studentAnswerRepo;
        this.courseService = courseService;
        this.sectionService = sectionService;
        this.enrollmentLookup = enrollmentLookup;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public QuestionLectureVM create(QuestionLecturePostVM questionLecturePostVM) {
        log.info("received questionLecturePostVM: {}", questionLecturePostVM);
        Lecture lecture = lectureService
                .findEntityById(questionLecturePostVM.lectureId())
                .orElseThrow(
                        () -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, questionLecturePostVM.lectureId()));
        enrollmentLookup.requireEnrolled(lecture.getSection().getCourse().getId());
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        QuestionLecture questionLecture = QuestionLecture.builder()
                .title(questionLecturePostVM.title())
                .description(questionLecturePostVM.description())
                .lecture(lecture)
                .student(student)
                .build();

        QuestionLecture savedQuestionLecture = questionLectureRepo.saveAndFlush(questionLecture);
        eventPublisher.publishEvent(new QuestionCreatedEvent(savedQuestionLecture.getId()));
        return QuestionLectureVM.fromModel(savedQuestionLecture);
    }

    @Override
    @Transactional
    public QuestionLectureVM update(QuestionLecturePostVM questionLecturePostVM, Long questionLectureId) {
        log.info("update questionLecturePostVM: {} with id: {}", questionLecturePostVM, questionLectureId);
        QuestionLecture questionLecture = findQuestion(questionLectureId);
        SecurityUtils.requireCurrentUser(questionLecture.getStudent().getEmail());
        enrollmentLookup.requireEnrolled(
                questionLecture.getLecture().getSection().getCourse().getId());
        questionLecture.setTitle(questionLecturePostVM.title());
        questionLecture.setDescription(questionLecturePostVM.description());
        QuestionLecture savedQuestionLecture = questionLectureRepo.saveAndFlush(questionLecture);

        return QuestionLectureVM.fromModel(savedQuestionLecture);
    }

    @Override
    @Transactional
    public void delete(Long questionLectureId) {
        log.info("deleting question with id: {}", questionLectureId);
        QuestionLecture questionLecture = findQuestion(questionLectureId);
        DiscussionAccess.requireAuthorOrAdmin(questionLecture.getStudent().getEmail(), ERole.ROLE_STUDENT);
        if (questionLecture.getStudentAnswers().size() > 0
                || questionLecture.getUserAnswers().size() > 0) {
            throw new ApplicationException(ErrorCode.QUESTION_ALREADY_ANSWERED);
        }
        questionLectureRepo.deleteById(questionLectureId);
    }

    private QuestionLecture findQuestion(Long questionLectureId) {
        return questionLectureRepo
                .findById(questionLectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_LECTURE_NOT_FOUND, questionLectureId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionLectureGetVM> getByLectureId(Long lectureId) {
        lectureService
                .findEntityById(lectureId)
                .ifPresent(lecture -> enrollmentLookup.requireCourseAccess(
                        lecture.getSection().getCourse()));

        List<QuestionLecture> questionLectures = questionLectureRepo.getByLectureId(lectureId);

        List<QuestionLectureGetVM> questionLectureGetVMS = questionLectures.stream()
                .map(questionLecture -> {
                    List<AnswerLecture> answerLectures = new ArrayList<>();

                    List<UserAnswer> userAnswers = userAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (UserAnswer userAnswer : userAnswers) {
                        answerLectures.add(AnswerLecture.fromModelUser(userAnswer));
                    }
                    List<StudentAnswer> studentAnswers =
                            studentAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (StudentAnswer studentAnswer : studentAnswers) {
                        answerLectures.add(AnswerLecture.fromModelStudent(studentAnswer));
                    }
                    answerLectures.sort(Comparator.comparing(AnswerLecture::createdAt));
                    return QuestionLectureGetVM.fromModel(questionLecture, answerLectures);
                })
                .toList();
        return questionLectureGetVMS;
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionLectureGetVM> getByCourse(Long courseId) {
        courseService.findEntityById(courseId).ifPresent(enrollmentLookup::requireCourseAccess);
        List<QuestionLecture> questionLectures = questionLectureRepo.getByCourse(courseId);

        List<QuestionLectureGetVM> questionLectureGetVMS = questionLectures.stream()
                .map(questionLecture -> {
                    List<AnswerLecture> answerLectures = new ArrayList<>();

                    List<UserAnswer> userAnswers = userAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (UserAnswer userAnswer : userAnswers) {
                        answerLectures.add(AnswerLecture.fromModelUser(userAnswer));
                    }
                    List<StudentAnswer> studentAnswers =
                            studentAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (StudentAnswer studentAnswer : studentAnswers) {
                        answerLectures.add(AnswerLecture.fromModelStudent(studentAnswer));
                    }
                    answerLectures.sort(Comparator.comparing(AnswerLecture::createdAt));
                    return QuestionLectureGetVM.fromModel(questionLecture, answerLectures);
                })
                .toList();
        return questionLectureGetVMS;
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionLectureGetVM> getBySection(Long sectionId) {
        sectionService
                .findEntityById(sectionId)
                .ifPresent(section -> enrollmentLookup.requireCourseAccess(section.getCourse()));
        List<QuestionLecture> questionLectures = questionLectureRepo.getBySection(sectionId);

        List<QuestionLectureGetVM> questionLectureGetVMS = questionLectures.stream()
                .map(questionLecture -> {
                    List<AnswerLecture> answerLectures = new ArrayList<>();

                    List<UserAnswer> userAnswers = userAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (UserAnswer userAnswer : userAnswers) {
                        answerLectures.add(AnswerLecture.fromModelUser(userAnswer));
                    }
                    List<StudentAnswer> studentAnswers =
                            studentAnswerRepo.getByQuestionLectureId(questionLecture.getId());
                    for (StudentAnswer studentAnswer : studentAnswers) {
                        answerLectures.add(AnswerLecture.fromModelStudent(studentAnswer));
                    }
                    answerLectures.sort(Comparator.comparing(AnswerLecture::createdAt));
                    return QuestionLectureGetVM.fromModel(questionLecture, answerLectures);
                })
                .toList();
        return questionLectureGetVMS;
    }
}
