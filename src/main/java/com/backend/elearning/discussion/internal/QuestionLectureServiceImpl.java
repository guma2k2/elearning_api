package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.response.PageResponse;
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
import com.backend.elearning.discussion.model.QuestionLecturePutVM;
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
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class QuestionLectureServiceImpl implements QuestionLectureService {

    private static final Sort NEWEST_FIRST = Sort.by("createdAt", "id").descending();

    private final QuestionLectureRepo questionLectureRepo;
    private final StudentService studentService;
    private final LectureService lectureService;

    private final UserAnswerRepo userAnswerRepo;
    private final StudentAnswerRepo studentAnswerRepo;

    private final CourseService courseService;
    private final SectionService sectionService;
    private final EnrollmentLookup enrollmentLookup;
    private final RateLimiter rateLimiter;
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
            RateLimiter rateLimiter,
            ApplicationEventPublisher eventPublisher) {
        this.questionLectureRepo = questionLectureRepo;
        this.studentService = studentService;
        this.lectureService = lectureService;
        this.userAnswerRepo = userAnswerRepo;
        this.studentAnswerRepo = studentAnswerRepo;
        this.courseService = courseService;
        this.sectionService = sectionService;
        this.enrollmentLookup = enrollmentLookup;
        this.rateLimiter = rateLimiter;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public QuestionLectureVM create(QuestionLecturePostVM questionLecturePostVM) {
        log.info("creating question for lecture with id: {}", questionLecturePostVM.lectureId());
        Lecture lecture = lectureService
                .findEntityById(questionLecturePostVM.lectureId())
                .orElseThrow(
                        () -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, questionLecturePostVM.lectureId()));
        enrollmentLookup.requireEnrolled(lecture.getSection().getCourse().getId());
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        rateLimiter.consume(RateLimitRule.STUDENT_QUESTION, student.getId().toString());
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
    public QuestionLectureVM update(QuestionLecturePutVM questionLecturePutVM, Long questionLectureId) {
        log.info("updating question with id: {}", questionLectureId);
        QuestionLecture questionLecture = lockQuestion(questionLectureId);
        SecurityUtils.requireCurrentUser(questionLecture.getStudent().getEmail());
        enrollmentLookup.requireEnrolled(
                questionLecture.getLecture().getSection().getCourse().getId());
        questionLecture.setTitle(questionLecturePutVM.title());
        questionLecture.setDescription(questionLecturePutVM.description());
        QuestionLecture savedQuestionLecture = questionLectureRepo.saveAndFlush(questionLecture);

        return QuestionLectureVM.fromModel(savedQuestionLecture);
    }

    @Override
    @Transactional
    public void delete(Long questionLectureId) {
        log.info("deleting question with id: {}", questionLectureId);
        QuestionLecture questionLecture = lockQuestion(questionLectureId);
        DiscussionAccess.requireAuthorOrAdmin(questionLecture.getStudent().getEmail(), ERole.ROLE_STUDENT);
        if (questionLecture.getStudentAnswers().size() > 0
                || questionLecture.getUserAnswers().size() > 0) {
            throw new ApplicationException(ErrorCode.QUESTION_ALREADY_ANSWERED);
        }
        questionLectureRepo.deleteById(questionLectureId);
    }

    private QuestionLecture lockQuestion(Long questionLectureId) {
        return questionLectureRepo
                .findByIdForUpdate(questionLectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_LECTURE_NOT_FOUND, questionLectureId));
    }

    @Override
    @Transactional(readOnly = true)
    public QuestionLectureGetVM getById(Long questionLectureId) {
        QuestionLecture questionLecture = questionLectureRepo
                .findByIdAndLectureDeletedAtIsNull(questionLectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_LECTURE_NOT_FOUND, questionLectureId));
        enrollmentLookup.requireCourseAccess(
                questionLecture.getLecture().getSection().getCourse());
        return withAnswers(List.of(questionLecture)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<QuestionLectureGetVM> getByLectureId(Long lectureId, int pageNum, int pageSize) {
        lectureService
                .findEntityById(lectureId)
                .ifPresent(lecture -> enrollmentLookup.requireCourseAccess(
                        lecture.getSection().getCourse()));
        return toResponse(questionLectureRepo.findByLectureIdAndLectureDeletedAtIsNull(
                lectureId, PageRequest.of(pageNum, pageSize, NEWEST_FIRST)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<QuestionLectureGetVM> getByCourse(Long courseId, int pageNum, int pageSize) {
        courseService.findEntityById(courseId).ifPresent(enrollmentLookup::requireCourseAccess);
        return toResponse(questionLectureRepo.findByLectureSectionCourseIdAndLectureDeletedAtIsNull(
                courseId, PageRequest.of(pageNum, pageSize, NEWEST_FIRST)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<QuestionLectureGetVM> getBySection(Long sectionId, int pageNum, int pageSize) {
        sectionService
                .findEntityById(sectionId)
                .ifPresent(section -> enrollmentLookup.requireCourseAccess(section.getCourse()));
        return toResponse(questionLectureRepo.findByLectureSectionIdAndLectureDeletedAtIsNull(
                sectionId, PageRequest.of(pageNum, pageSize, NEWEST_FIRST)));
    }

    private PageResponse<QuestionLectureGetVM> toResponse(Page<QuestionLecture> questionLectures) {
        return PageResponse.from(questionLectures, withAnswers(questionLectures.getContent()));
    }

    /** Loads the answers of all questions at once. Answers with the same time: students first, then by id. */
    private List<QuestionLectureGetVM> withAnswers(List<QuestionLecture> questionLectures) {
        List<Long> ids = questionLectures.stream().map(QuestionLecture::getId).toList();
        Map<Long, List<AnswerLecture>> answers = Stream.concat(
                        studentAnswerRepo.findByQuestionLectureIdInOrderById(ids).stream()
                                .map(PostedAnswer::from),
                        userAnswerRepo.findByQuestionLectureIdInOrderById(ids).stream()
                                .map(PostedAnswer::from))
                .sorted(Comparator.comparing(PostedAnswer::createdAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .collect(Collectors.groupingBy(
                        PostedAnswer::questionLectureId,
                        Collectors.mapping(PostedAnswer::answer, Collectors.toList())));
        return questionLectures.stream()
                .map(questionLecture -> QuestionLectureGetVM.fromModel(
                        questionLecture, answers.getOrDefault(questionLecture.getId(), List.of())))
                .toList();
    }

    /** Keeps the time of an answer, because the response only has it as text that does not sort. */
    private record PostedAnswer(Long questionLectureId, LocalDateTime createdAt, AnswerLecture answer) {

        private static PostedAnswer from(StudentAnswer answer) {
            return new PostedAnswer(
                    answer.getQuestionLecture().getId(), answer.getCreatedAt(), AnswerLecture.fromModelStudent(answer));
        }

        private static PostedAnswer from(UserAnswer answer) {
            return new PostedAnswer(
                    answer.getQuestionLecture().getId(), answer.getCreatedAt(), AnswerLecture.fromModelUser(answer));
        }
    }
}
