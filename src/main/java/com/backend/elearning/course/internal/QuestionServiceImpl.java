package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.Phrase;
import com.backend.elearning.course.model.Answer;
import com.backend.elearning.course.model.AnswerVM;
import com.backend.elearning.course.model.Question;
import com.backend.elearning.course.model.QuestionPostVM;
import com.backend.elearning.course.model.QuestionType;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.QuestionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionServiceImpl implements QuestionService {
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final QuizRepository quizRepository;
    private final CourseEdits courseEdits;

    public QuestionServiceImpl(
            QuestionRepository questionRepository,
            AnswerRepository answerRepository,
            QuizRepository quizRepository,
            CourseEdits courseEdits) {
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.quizRepository = quizRepository;
        this.courseEdits = courseEdits;
    }

    @Override
    @Transactional
    public QuestionVM create(QuestionPostVM questionVM) {
        courseEdits.startContentEdit(quizRepository
                .findCourseId(questionVM.quizId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, questionVM.quizId())));
        Quiz quiz = quizRepository
                .findByIdAndDeletedAtIsNull(questionVM.quizId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, questionVM.quizId()));
        requireCorrectAnswers(
                questionVM.type(),
                questionVM.answers().stream().filter(AnswerVM::correct).count());
        Question question = Question.builder()
                .title(questionVM.title())
                .type(questionVM.type())
                .quiz(quiz)
                .build();
        Question savedQuestion = questionRepository.saveAndFlush(question);
        List<AnswerVM> answerVMS = new ArrayList<>();
        if (!questionVM.answers().isEmpty()) {
            questionVM.answers().forEach(answerVM -> {
                Answer answer = Answer.builder()
                        .answerText(answerVM.answerText())
                        .correct(answerVM.correct())
                        .reason(answerVM.reason())
                        .question(savedQuestion)
                        .build();
                Answer savedAnswer = answerRepository.saveAndFlush(answer);
                answerVMS.add(AnswerVM.fromModel(savedAnswer));
            });
        }
        return QuestionVM.fromModel(savedQuestion, answerVMS);
    }

    @Override
    @Transactional
    public QuestionVM update(QuestionPostVM questionPostVM, Long questionId) {
        Question question = startEdit(questionId);
        if (!Objects.equals(question.getQuiz().getId(), questionPostVM.quizId())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        question.setTitle(questionPostVM.title());
        question.setType(questionPostVM.type());
        Map<Long, Answer> ownAnswers =
                question.getAnswers().stream().collect(Collectors.toMap(Answer::getId, Function.identity()));
        List<Answer> sentAnswers = questionPostVM.answers().stream()
                .map(answerVM -> toAnswer(answerVM, question, ownAnswers))
                .toList();
        // Stored answers that the request leaves out are kept, so they count too.
        long correctAnswers = Stream.concat(question.getAnswers().stream(), sentAnswers.stream())
                .distinct()
                .filter(Answer::isCorrect)
                .count();
        requireCorrectAnswers(question.getType(), correctAnswers);
        List<AnswerVM> answerVMS = sentAnswers.stream()
                .map(answer -> AnswerVM.fromModel(answerRepository.saveAndFlush(answer)))
                .toList();
        return QuestionVM.fromModel(question, answerVMS);
    }

    @Override
    @Transactional
    public void delete(Long questionId) {
        questionRepository.delete(startEdit(questionId));
    }

    @Override
    @Transactional
    public void deleteAnswer(Long questionId, Long answerId) {
        Question question = startEdit(questionId);
        if (!question.getAnswers().removeIf(answer -> answer.getId().equals(answerId))) {
            throw new ApplicationException(ErrorCode.ANSWER_NOT_FOUND, answerId);
        }
        requireCorrectAnswers(
                question.getType(),
                question.getAnswers().stream().filter(Answer::isCorrect).count());
    }

    private Question startEdit(Long questionId) {
        courseEdits.startContentEdit(questionRepository
                .findCourseId(questionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_NOT_FOUND, questionId)));
        return questionRepository
                .findByIdReturnAnswers(questionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_NOT_FOUND, questionId));
    }

    private static Answer toAnswer(AnswerVM answerVM, Question question, Map<Long, Answer> ownAnswers) {
        if (answerVM.id() == null) {
            return Answer.builder()
                    .answerText(answerVM.answerText())
                    .correct(answerVM.correct())
                    .reason(answerVM.reason())
                    .question(question)
                    .build();
        }
        Answer answer = Optional.ofNullable(ownAnswers.get(answerVM.id()))
                .orElseThrow(() -> new ApplicationException(ErrorCode.ANSWER_NOT_FOUND, answerVM.id()));
        answer.setAnswerText(answerVM.answerText());
        answer.setCorrect(answerVM.correct());
        answer.setReason(answerVM.reason());
        return answer;
    }

    private static void requireCorrectAnswers(QuestionType type, long correctAnswers) {
        switch (type) {
            case SINGLE_CHOICE -> {
                if (correctAnswers != 1) {
                    throw new ApplicationException(
                            ErrorCode.INVALID_CORRECT_ANSWERS,
                            Phrase.of("phrase.question.single", "single"),
                            Phrase.of("phrase.question.one_correct", "exactly 1 correct answer"));
                }
            }
            case MULTIPLE_CHOICE -> {
                if (correctAnswers < 2) {
                    throw new ApplicationException(
                            ErrorCode.INVALID_CORRECT_ANSWERS,
                            Phrase.of("phrase.question.multiple", "multiple"),
                            Phrase.of("phrase.question.two_correct", "at least 2 correct answers"));
                }
            }
        }
    }

    @Override
    public List<QuestionVM> getByQuizId(Long quizId) {
        List<Question> questions = questionRepository.findByQuiz(quizId);
        List<QuestionVM> questionVMS = questions.stream()
                .map(question -> {
                    List<AnswerVM> answers = question.getAnswers().stream()
                            .map(AnswerVM::fromModel)
                            .toList();
                    return QuestionVM.fromModel(question, answers);
                })
                .toList();
        return questionVMS;
    }

    @Override
    @Transactional(readOnly = true)
    public QuestionVM getById(Long questionId) {
        Question question = questionRepository
                .findByIdReturnAnswers(questionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.QUESTION_NOT_FOUND, questionId));
        CourseAccess.requireOwnerOrAdmin(question.getQuiz().getSection().getCourse());
        List<AnswerVM> answerVMS =
                question.getAnswers().stream().map(AnswerVM::fromModel).toList();
        return QuestionVM.fromModel(question, answerVMS);
    }
}
