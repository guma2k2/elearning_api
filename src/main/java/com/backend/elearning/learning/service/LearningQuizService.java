package com.backend.elearning.learning.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.QuizService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningQuizRepository;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.LearningQuizPostVM;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningQuizService {

    private final LearningQuizRepository learningQuizRepository;
    private final StudentService studentService;

    private final QuizService quizService;

    private final EnrollmentLookup enrollmentLookup;

    public LearningQuizService(
            LearningQuizRepository learningQuizRepository,
            StudentService studentService,
            QuizService quizService,
            EnrollmentLookup enrollmentLookup) {
        this.learningQuizRepository = learningQuizRepository;
        this.studentService = studentService;
        this.quizService = quizService;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Transactional
    public void create(LearningQuizPostVM learningQuizPostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Quiz quiz = quizService
                .findEntityById(learningQuizPostVM.quizId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, learningQuizPostVM.quizId()));
        enrollmentLookup.requireEnrolled(quiz.getSection().getCourse().getId());
        Optional<LearningQuiz> learningQuizOptional =
                learningQuizRepository.findByEmailAndQuizId(email, learningQuizPostVM.quizId());
        if (learningQuizOptional.isPresent()) {
            learningQuizOptional.get().setAccessTime(LocalDateTime.now());
            learningQuizOptional.get().setFinished(learningQuizPostVM.finished());
            learningQuizRepository.save(learningQuizOptional.get());
        } else {
            Student student = studentService.findEntityByEmail(email).orElseThrow();
            LearningQuiz learningQuiz = LearningQuiz.builder()
                    .quiz(quiz)
                    .student(student)
                    .accessTime(LocalDateTime.now())
                    .finished(learningQuizPostVM.finished())
                    .build();
            learningQuizRepository.save(learningQuiz);
        }
    }
}
