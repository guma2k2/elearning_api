package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.course.service.QuizService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class QuizServiceImpl implements QuizService {
    private final QuizRepository quizRepository;
    private final SectionRepository sectionRepository;
    private final CourseEdits courseEdits;
    private final List<ContentUseCheck> contentUseChecks;

    public QuizServiceImpl(
            QuizRepository quizRepository,
            SectionRepository sectionRepository,
            CourseEdits courseEdits,
            List<ContentUseCheck> contentUseChecks) {
        this.quizRepository = quizRepository;
        this.sectionRepository = sectionRepository;
        this.courseEdits = courseEdits;
        this.contentUseChecks = contentUseChecks;
    }

    @Override
    @Transactional
    public QuizVM create(QuizPostVM quizPostVM) {
        log.info("received quizPostVM: {}", quizPostVM);
        courseEdits.startContentEdit(sectionRepository
                .findCourseId(quizPostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizPostVM.sectionId())));
        Section section = sectionRepository
                .findById(quizPostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizPostVM.sectionId()));
        Quiz quiz = Quiz.builder()
                .title(quizPostVM.title())
                .number(quizPostVM.number())
                .description(quizPostVM.description())
                .section(section)
                .build();
        Quiz savedQuiz = quizRepository.save(quiz);
        return new QuizVM(savedQuiz);
    }

    @Override
    @Transactional
    public QuizVM update(QuizPostVM quizPutVM, Long quizId) {
        log.info("received quizPutVM: {}", quizPutVM);
        startEdit(quizId);
        Quiz quiz = quizRepository
                .findByIdReturnSection(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizId));
        if (!Objects.equals(quiz.getSection().getId(), quizPutVM.sectionId())) {
            throw new ApplicationException(ErrorCode.LECTURE_SECTION_MISMATCH, quizPutVM.sectionId());
        }
        quiz.setTitle(quizPutVM.title());
        quiz.setDescription(quizPutVM.description());
        quiz.setNumber(quizPutVM.number());
        Quiz savedQuiz = quizRepository.saveAndFlush(quiz);
        return new QuizVM(savedQuiz);
    }

    @Override
    @Transactional
    public void delete(Long quizId) {
        startEdit(quizId);
        Quiz quiz = quizRepository
                .findByIdReturnSection(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizId));
        boolean canDelete = quiz.getQuestions().isEmpty();
        if (!canDelete) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        contentUseChecks.forEach(check -> check.requireQuizUnused(quizId));
        try {
            quizRepository.delete(quiz);
            quizRepository.flush();
        } catch (DataIntegrityViolationException _) {
            // A student finished the quiz after the check.
            throw new ApplicationException(ErrorCode.QUIZ_IN_USE, quizId);
        }
    }

    private void startEdit(Long quizId) {
        courseEdits.startContentEdit(quizRepository
                .findCourseId(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizId)));
    }

    @Override
    public Optional<Quiz> findEntityById(Long id) {
        return quizRepository.findById(id);
    }

    @Override
    public List<Quiz> findEntitiesBySectionId(Long sectionId) {
        return quizRepository.findBySectionId(sectionId);
    }
}
