package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.service.LectureService;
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

    public QuestionLectureServiceImpl(
            QuestionLectureRepo questionLectureRepo,
            StudentService studentService,
            LectureService lectureService,
            UserAnswerRepo userAnswerRepo,
            StudentAnswerRepo studentAnswerRepo) {
        this.questionLectureRepo = questionLectureRepo;
        this.studentService = studentService;
        this.lectureService = lectureService;
        this.userAnswerRepo = userAnswerRepo;
        this.studentAnswerRepo = studentAnswerRepo;
    }

    @Override
    public QuestionLectureVM create(QuestionLecturePostVM questionLecturePostVM) {
        log.info("received questionLecturePostVM: {}", questionLecturePostVM);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Lecture lecture =
                lectureService.findEntityById(questionLecturePostVM.lectureId()).orElseThrow();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        QuestionLecture questionLecture = QuestionLecture.builder()
                .title(questionLecturePostVM.title())
                .description(questionLecturePostVM.description())
                .lecture(lecture)
                .student(student)
                .build();

        QuestionLecture savedQuestionLecture = questionLectureRepo.saveAndFlush(questionLecture);
        return QuestionLectureVM.fromModel(savedQuestionLecture);
    }

    @Override
    @Transactional
    public QuestionLectureVM update(QuestionLecturePostVM questionLecturePostVM, Long questionLectureId) {
        log.info("update questionLecturePostVM: {} with id: {}", questionLecturePostVM, questionLectureId);
        QuestionLecture questionLecture =
                questionLectureRepo.findById(questionLectureId).orElseThrow();
        SecurityUtils.requireCurrentUser(questionLecture.getStudent().getEmail());
        questionLecture.setTitle(questionLecturePostVM.title());
        questionLecture.setDescription(questionLecturePostVM.description());
        QuestionLecture savedQuestionLecture = questionLectureRepo.saveAndFlush(questionLecture);

        return QuestionLectureVM.fromModel(savedQuestionLecture);
    }

    @Override
    @Transactional
    public void delete(Long questionLectureId) {
        log.info("deleting question with id: {}", questionLectureId);
        QuestionLecture questionLecture =
                questionLectureRepo.findById(questionLectureId).orElseThrow();
        if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
            SecurityUtils.requireCurrentUser(questionLecture.getStudent().getEmail());
        }
        if (questionLecture.getStudentAnswers().size() > 0
                || questionLecture.getUserAnswers().size() > 0) {
            throw new ApplicationException(ErrorCode.QUESTION_ALREADY_ANSWERED);
        }
        questionLectureRepo.deleteById(questionLectureId);
    }

    @Override
    public List<QuestionLectureGetVM> getByLectureId(Long lectureId) {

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
    public List<QuestionLectureGetVM> getByCourse(Long courseId) {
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
    public List<QuestionLectureGetVM> getBySection(Long sectionId) {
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
