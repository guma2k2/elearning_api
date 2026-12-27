package com.backend.elearning.discussion.internal;

import com.backend.elearning.common.websocket.SocketDestination;
import com.backend.elearning.discussion.api.AnswerCreatedEvent;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Sends a new answer to everyone who has its question open. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AnswerBroadcaster {

    StudentAnswerRepo studentAnswerRepo;
    UserAnswerRepo userAnswerRepo;
    SimpMessagingTemplate messagingTemplate;

    /** The answer may have been deleted since it was saved. */
    @ApplicationModuleListener
    public void on(AnswerCreatedEvent event) {
        switch (event.authorType()) {
            case STUDENT ->
                studentAnswerRepo
                        .findById(event.answerId())
                        .ifPresent(answer -> send(answer.getQuestionLecture(), AnswerLecture.fromModelStudent(answer)));
            case STAFF ->
                userAnswerRepo
                        .findById(event.answerId())
                        .ifPresent(answer -> send(answer.getQuestionLecture(), AnswerLecture.fromModelUser(answer)));
        }
    }

    private void send(QuestionLecture question, AnswerLecture answer) {
        messagingTemplate.convertAndSend(SocketDestination.QUESTION + question.getId(), AnswerMessage.from(answer));
    }
}
