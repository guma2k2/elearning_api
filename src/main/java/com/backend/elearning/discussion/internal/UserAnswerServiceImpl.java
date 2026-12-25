package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.discussion.model.UserAnswerPostVM;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.discussion.service.UserAnswerService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.UserService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAnswerServiceImpl implements UserAnswerService {

    private final UserAnswerRepo userAnswerRepo;
    private final QuestionLectureRepo questionLectureRepo;
    private final UserService userService;

    public UserAnswerServiceImpl(
            UserAnswerRepo userAnswerRepo, QuestionLectureRepo questionLectureRepo, UserService userService) {
        this.userAnswerRepo = userAnswerRepo;
        this.questionLectureRepo = questionLectureRepo;
        this.userService = userService;
    }

    @Override
    public AnswerLecture create(UserAnswerPostVM userAnswerPostVM) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        QuestionLecture questionLecture = questionLectureRepo
                .findById(userAnswerPostVM.questionLectureId())
                .orElseThrow();
        User user = userService.findEntityByEmail(email).orElseThrow();
        UserAnswer userAnswer = UserAnswer.builder()
                .content(userAnswerPostVM.content())
                .user(user)
                .questionLecture(questionLecture)
                .build();

        UserAnswer savedUserAnswer = userAnswerRepo.saveAndFlush(userAnswer);
        return AnswerLecture.fromModelUser(savedUserAnswer);
    }

    @Override
    @Transactional
    public AnswerLecture update(UserAnswerPostVM userAnswerPostVM, Long userAnswerId) {
        UserAnswer userAnswer = userAnswerRepo.findById(userAnswerId).orElseThrow();
        SecurityUtils.requireCurrentUser(userAnswer.getUser().getEmail());
        userAnswer.setContent(userAnswerPostVM.content());
        UserAnswer savedUserAnswer = userAnswerRepo.saveAndFlush(userAnswer);
        return AnswerLecture.fromModelUser(savedUserAnswer);
    }

    @Override
    @Transactional
    public void delete(Long answerLectureId) {
        userAnswerRepo.findById(answerLectureId).ifPresent(userAnswer -> {
            if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
                SecurityUtils.requireCurrentUser(userAnswer.getUser().getEmail());
            }
            userAnswerRepo.delete(userAnswer);
        });
    }
}
