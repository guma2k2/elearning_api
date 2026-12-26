package com.backend.elearning.course.model;

import java.util.List;

public record QuestionVM(Long id, String title, QuestionType type, List<AnswerVM> answers) {
    public static QuestionVM fromModel(Question question, List<AnswerVM> answerVMS) {
        return new QuestionVM(question.getId(), question.getTitle(), question.getType(), answerVMS);
    }
}
