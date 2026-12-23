package com.backend.elearning.course.service;

import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import java.util.List;
import java.util.Optional;

public interface QuizService {
    QuizVM create(QuizPostVM quizPostVM);

    QuizVM update(QuizPostVM quizPutVM, Long quizId);

    void delete(Long quizId);

    Optional<Quiz> findEntityById(Long id);

    List<Quiz> findEntitiesBySectionId(Long sectionId);
}
