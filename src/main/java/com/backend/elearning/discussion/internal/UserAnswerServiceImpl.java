package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.discussion.api.AnswerCreatedEvent;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.discussion.model.UserAnswerPostVM;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.discussion.service.UserAnswerService;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAnswerServiceImpl implements UserAnswerService {

    private final UserAnswerRepo userAnswerRepo;
    private final QuestionLectureRepo questionLectureRepo;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;

    public UserAnswerServiceImpl(
            UserAnswerRepo userAnswerRepo,
            QuestionLectureRepo questionLectureRepo,
            UserService userService,
            ApplicationEventPublisher eventPublisher) {
        this.userAnswerRepo = userAnswerRepo;
        this.questionLectureRepo = questionLectureRepo;
        this.userService = userService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public AnswerLecture create(UserAnswerPostVM userAnswerPostVM) {
        QuestionLecture questionLecture = questionLectureRepo
                .findByIdForUpdate(userAnswerPostVM.questionLectureId())
                .orElseThrow(() -> new ApplicationException(
                        ErrorCode.QUESTION_LECTURE_NOT_FOUND, userAnswerPostVM.questionLectureId()));
        requireOwnerOrAdmin(questionLecture);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userService.findEntityByEmail(email).orElseThrow();
        UserAnswer userAnswer = UserAnswer.builder()
                .content(userAnswerPostVM.content())
                .user(user)
                .questionLecture(questionLecture)
                .build();

        UserAnswer savedUserAnswer = userAnswerRepo.saveAndFlush(userAnswer);
        eventPublisher.publishEvent(new AnswerCreatedEvent(AccountType.STAFF, savedUserAnswer.getId()));
        return AnswerLecture.fromModelUser(savedUserAnswer);
    }

    @Override
    @Transactional
    public AnswerLecture update(AnswerPutVM answerPutVM, Long userAnswerId) {
        UserAnswer userAnswer = userAnswerRepo
                .findById(userAnswerId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ANSWER_NOT_FOUND, userAnswerId));
        SecurityUtils.requireCurrentUser(userAnswer.getUser().getEmail());
        requireOwnerOrAdmin(userAnswer.getQuestionLecture());
        userAnswer.setContent(answerPutVM.content());
        UserAnswer savedUserAnswer = userAnswerRepo.saveAndFlush(userAnswer);
        return AnswerLecture.fromModelUser(savedUserAnswer);
    }

    @Override
    @Transactional
    public void delete(Long answerLectureId) {
        userAnswerRepo.findById(answerLectureId).ifPresent(userAnswer -> {
            DiscussionAccess.requireAuthorOrAdmin(userAnswer.getUser().getEmail(), ERole.ROLE_INSTRUCTOR);
            userAnswerRepo.delete(userAnswer);
        });
    }

    private static void requireOwnerOrAdmin(QuestionLecture questionLecture) {
        CourseAccess.requireOwnerOrAdmin(
                questionLecture.getLecture().getSection().getCourse());
    }
}
