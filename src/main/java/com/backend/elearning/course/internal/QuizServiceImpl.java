package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.QuizService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class QuizServiceImpl implements QuizService {
    private final QuizRepository quizRepository;
    private final SectionRepository sectionRepository;

    public QuizServiceImpl(QuizRepository quizRepository, SectionRepository sectionRepository) {
        this.quizRepository = quizRepository;
        this.sectionRepository = sectionRepository;
    }

    @Override
    @Transactional
    public QuizVM create(QuizPostVM quizPostVM) {
        log.info("received quizPostVM: {}", quizPostVM);
        Section section = sectionRepository
                .findById(quizPostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizPostVM.sectionId()));
        CourseAccess.requireOwnerOrAdmin(section.getCourse());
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
        Quiz quiz = quizRepository
                .findByIdReturnSection(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizId));
        CourseAccess.requireOwnerOrAdmin(quiz.getSection().getCourse());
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
        Quiz quiz = quizRepository
                .findByIdReturnSection(quizId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, quizId));
        CourseAccess.requireOwnerOrAdmin(quiz.getSection().getCourse());
        boolean canDelete = quiz.getQuestions().isEmpty();
        if (!canDelete) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        quizRepository.delete(quiz);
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
