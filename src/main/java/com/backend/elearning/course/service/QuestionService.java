package com.backend.elearning.course.service;

import com.backend.elearning.course.model.QuestionPostVM;
import com.backend.elearning.course.model.QuestionVM;
import java.util.List;

public interface QuestionService {
    QuestionVM create(QuestionPostVM questionPostVM);

    QuestionVM update(QuestionPostVM questionPostVM, Long questionId);

    /** Removes the question and its answers for good. */
    void delete(Long questionId);

    /** Refused when the remaining answers would not fit the type of the question. */
    void deleteAnswer(Long questionId, Long answerId);

    List<QuestionVM> getByQuizId(Long quizId);

    /** For the owner of the course and admins. */
    QuestionVM getById(Long questionId);
}
