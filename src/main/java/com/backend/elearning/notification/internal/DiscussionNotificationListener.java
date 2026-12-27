package com.backend.elearning.notification.internal;

import com.backend.elearning.discussion.api.AnswerCreatedEvent;
import com.backend.elearning.discussion.api.DiscussionPost;
import com.backend.elearning.discussion.api.QuestionCreatedEvent;
import com.backend.elearning.discussion.service.DiscussionPostService;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/** Skips a question or an answer that was deleted since. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DiscussionNotificationListener {

    private static final int MAX_EXCERPT_LENGTH = 200;

    DiscussionPostService discussionPostService;
    StudentService studentService;
    UserService userService;
    NotificationRecorder notificationRecorder;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(QuestionCreatedEvent event) {
        discussionPostService
                .findQuestion(event.questionId())
                .ifPresent(question -> record(
                        NotificationType.NEW_QUESTION,
                        NotificationEventKey.question(event.questionId()),
                        question,
                        findOwner(question)));
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(AnswerCreatedEvent event) {
        discussionPostService
                .findAnswer(event.authorType(), event.answerId())
                .ifPresent(answer -> record(
                        NotificationType.NEW_ANSWER,
                        NotificationEventKey.answer(event.authorType(), event.answerId()),
                        answer,
                        findReader(answer)));
    }

    /** The student who asked, or the course owner when that student writes again. */
    private List<? extends MfaAccount> findReader(DiscussionPost answer) {
        AccountRef askedBy = new AccountRef(AccountType.STUDENT, answer.askedById());
        return answer.author().equals(askedBy)
                ? findOwner(answer)
                : studentService.findEntityById(answer.askedById()).stream().toList();
    }

    private List<? extends MfaAccount> findOwner(DiscussionPost post) {
        return Optional.ofNullable(post.courseOwnerId()).flatMap(userService::findEntityById).stream()
                .toList();
    }

    private void record(
            NotificationType type, String eventKey, DiscussionPost post, List<? extends MfaAccount> recipients) {
        NotificationData.Post data = new NotificationData.Post(
                post.courseId(),
                post.courseTitle(),
                post.courseSlug(),
                post.lectureId(),
                post.lectureTitle(),
                post.questionId(),
                post.questionTitle(),
                post.authorName(),
                excerptOf(post.text()));
        notificationRecorder.record(type, eventKey, data, recipients);
    }

    /** Counts characters as people see them, because half of an emoji cannot be saved. */
    private static @Nullable String excerptOf(@Nullable String text) {
        if (text == null || text.codePointCount(0, text.length()) <= MAX_EXCERPT_LENGTH) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, MAX_EXCERPT_LENGTH));
    }
}
