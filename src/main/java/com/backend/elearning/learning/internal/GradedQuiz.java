package com.backend.elearning.learning.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.AnswerVM;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.learning.model.QuizAttemptPostVM.ChosenAnswersVM;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** One attempt, with whether each question that can be graded was answered correctly. */
public record GradedQuiz(Map<QuestionVM, Boolean> results) {

    public static GradedQuiz grade(Long quizId, List<QuestionVM> questions, List<ChosenAnswersVM> chosen) {
        List<QuestionVM> gradable = questions.stream()
                .filter(question -> !correctIds(question).isEmpty())
                .toList();
        if (gradable.isEmpty()) {
            throw new ApplicationException(ErrorCode.QUIZ_NOT_GRADABLE, quizId);
        }
        Map<Long, Set<Long>> chosenByQuestion = chosenByQuestion(questions, chosen);
        Map<QuestionVM, Boolean> results = new LinkedHashMap<>();
        gradable.forEach(question ->
                results.put(question, isCorrect(question, chosenByQuestion.getOrDefault(question.id(), Set.of()))));
        return new GradedQuiz(results);
    }

    public int correctCount() {
        return (int) results.values().stream().filter(Boolean::booleanValue).count();
    }

    public int questionCount() {
        return results.size();
    }

    public int score() {
        return correctCount() * 100 / questionCount();
    }

    public boolean passed() {
        return score() >= LearningConstant.Quizzes.PASSING_PERCENT;
    }

    private static Map<Long, Set<Long>> chosenByQuestion(List<QuestionVM> questions, List<ChosenAnswersVM> chosen) {
        Map<Long, QuestionVM> questionsById =
                questions.stream().collect(Collectors.toMap(QuestionVM::id, Function.identity()));
        return chosen.stream()
                .collect(Collectors.toMap(
                        ChosenAnswersVM::questionId,
                        answers -> chosenIds(questionsById.get(answers.questionId()), answers)));
    }

    private static Set<Long> chosenIds(QuestionVM question, ChosenAnswersVM chosen) {
        if (question == null) {
            throw new ApplicationException(ErrorCode.QUESTION_NOT_FOUND, chosen.questionId());
        }
        if (chosen.answerIds() == null) {
            return Set.of();
        }
        Set<Long> known = question.answers().stream().map(AnswerVM::id).collect(Collectors.toSet());
        chosen.answerIds().stream()
                .filter(id -> !known.contains(id))
                .findFirst()
                .ifPresent(id -> {
                    throw new ApplicationException(ErrorCode.ANSWER_NOT_FOUND, id);
                });
        return Set.copyOf(chosen.answerIds());
    }

    private static boolean isCorrect(QuestionVM question, Set<Long> chosen) {
        Set<Long> correct = correctIds(question);
        return switch (question.type()) {
            case SINGLE_CHOICE -> chosen.size() == 1 && correct.containsAll(chosen);
            case MULTIPLE_CHOICE -> chosen.equals(correct);
        };
    }

    private static Set<Long> correctIds(QuestionVM question) {
        return question.answers().stream()
                .filter(AnswerVM::correct)
                .map(AnswerVM::id)
                .collect(Collectors.toSet());
    }
}
