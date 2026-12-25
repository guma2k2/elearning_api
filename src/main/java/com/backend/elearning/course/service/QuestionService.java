package com.backend.elearning.course.service;

import com.backend.elearning.course.model.QuestionPostVM;
import com.backend.elearning.course.model.QuestionVM;
import java.util.List;

public interface QuestionService {
    QuestionVM create(QuestionPostVM questionPostVM);

    QuestionVM update(QuestionPostVM questionPostVM, Long questionId);

    List<QuestionVM> getByQuizId(Long quizId);

    /** For the owner of the course and admins. */
    QuestionVM getById(Long questionId);
}
