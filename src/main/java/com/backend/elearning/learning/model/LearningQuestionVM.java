package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.AnswerVM;
import com.backend.elearning.course.model.QuestionType;
import com.backend.elearning.course.model.QuestionVM;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record LearningQuestionVM(Long id, String title, QuestionType type, List<LearningAnswerVM> answers) {

    /** {@code correct} and {@code reason} are left out until the student has finished the quiz. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LearningAnswerVM(Long id, String answerText, String reason, Boolean correct) {
        static LearningAnswerVM of(AnswerVM answer, boolean quizFinished) {
            return quizFinished
                    ? new LearningAnswerVM(answer.id(), answer.answerText(), answer.reason(), answer.correct())
                    : new LearningAnswerVM(answer.id(), answer.answerText(), null, null);
        }
    }

    static LearningQuestionVM of(QuestionVM question, boolean quizFinished) {
        return new LearningQuestionVM(
                question.id(),
                question.title(),
                question.type(),
                question.answers().stream()
                        .map(answer -> LearningAnswerVM.of(answer, quizFinished))
                        .toList());
    }
}
