package com.backend.elearning.learning.service;
import com.backend.elearning.learning.internal.LearningQuizRepository;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.LearningQuizPostVM;


import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.service.QuizService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class LearningQuizService {

    private final LearningQuizRepository learningQuizRepository;
    private final StudentService studentService;

    private final QuizService quizService;

    public LearningQuizService(LearningQuizRepository learningQuizRepository, StudentService studentService, QuizService quizService) {
        this.learningQuizRepository = learningQuizRepository;
        this.studentService = studentService;
        this.quizService = quizService;
    }

    public void create(LearningQuizPostVM learningQuizPostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Optional<LearningQuiz> learningQuizOptional = learningQuizRepository.findByEmailAndQuizId(email, learningQuizPostVM.quizId());
        if (learningQuizOptional.isPresent()) {
            learningQuizOptional.get().setAccessTime(LocalDateTime.now());
            learningQuizOptional.get().setFinished(learningQuizPostVM.finished());
            learningQuizRepository.save(learningQuizOptional.get());
        } else {
            Quiz quiz = quizService.findEntityById(learningQuizPostVM.quizId()).orElseThrow();
            Student student = studentService.findEntityByEmail(email).orElseThrow();
             LearningQuiz learningQuiz= LearningQuiz.builder()
                    .quiz(quiz)
                    .student(student)
                    .accessTime(LocalDateTime.now())
                    .finished(learningQuizPostVM.finished())
                    .build();
            learningQuizRepository.save(learningQuiz);
        }
    }

}
