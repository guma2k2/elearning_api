package com.backend.elearning.course.model;

import com.backend.elearning.course.model.AnswerVM;

import java.util.List;

public record QuestionVM(
        Long id,
        String title,
        List<AnswerVM> answers
) {
    public static QuestionVM fromModel (Question question, List<AnswerVM> answerVMS) {
        return new QuestionVM(question.getId(), question.getTitle(), answerVMS);
    }
}
