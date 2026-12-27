package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.QuestionService;
import com.backend.elearning.course.service.QuizService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.GradedQuiz;
import com.backend.elearning.learning.internal.LearningQuizRepository;
import com.backend.elearning.learning.internal.QuizAttemptRepository;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.QuizAttempt;
import com.backend.elearning.learning.model.QuizAttemptPostVM;
import com.backend.elearning.learning.model.QuizAttemptVM;
import com.backend.elearning.learning.model.QuizAttemptVM.AnswerResultVM;
import com.backend.elearning.learning.model.QuizAttemptVM.QuestionResultVM;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningQuizService {
    LearningQuizRepository learningQuizRepository;
    QuizAttemptRepository quizAttemptRepository;
    StudentService studentService;
    QuizService quizService;
    QuestionService questionService;
    EnrollmentLookup enrollmentLookup;
    VietnamClock clock;

    @Transactional
    public QuizAttemptVM submit(Long quizId, QuizAttemptPostVM request) {
        Quiz quiz = quizService
                .findEntityById(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, quizId));
        enrollmentLookup.requireEnrolled(quiz.getSection().getCourse().getId());
        String email = SecurityUtils.currentUserEmail();
        Student student = studentService
                .findEntityByEmail(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));
        GradedQuiz graded = GradedQuiz.grade(quizId, questionService.getByQuizId(quizId), request.answers());

        learningQuizRepository.insertIfAbsent(student.getId(), quizId, clock.now());
        LearningQuiz progress = learningQuizRepository
                .findForUpdate(student.getId(), quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, quizId));
        LocalDateTime now = clock.now();
        progress.setAccessTime(now);
        progress.setFinished(progress.isFinished() || graded.passed());
        quizAttemptRepository.save(QuizAttempt.builder()
                .student(student)
                .quiz(quiz)
                .correctCount(graded.correctCount())
                .questionCount(graded.questionCount())
                .passed(graded.passed())
                .submittedAt(now)
                .build());
        return toResult(graded, progress.isFinished());
    }

    private static QuizAttemptVM toResult(GradedQuiz graded, boolean finished) {
        List<QuestionResultVM> questions = graded.results().entrySet().stream()
                .map(result -> new QuestionResultVM(
                        result.getKey().id(), result.getValue(), finished ? answers(result.getKey()) : null))
                .toList();
        return new QuizAttemptVM(
                graded.score(), graded.passed(), finished, graded.correctCount(), graded.questionCount(), questions);
    }

    private static List<AnswerResultVM> answers(QuestionVM question) {
        return question.answers().stream()
                .map(answer -> new AnswerResultVM(answer.id(), answer.correct(), answer.reason()))
                .toList();
    }
}
