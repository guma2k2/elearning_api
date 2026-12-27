package com.backend.elearning.notification.internal;

import com.backend.elearning.common.websocket.SocketDestination;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/** Sends a new notification to every open tab of its recipient. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationPusher {

    NotificationRepository notificationRepository;
    NotificationMapper notificationMapper;
    SimpMessagingTemplate messagingTemplate;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(NotificationSavedEvent event) {
        if (!event.realtime()) {
            return;
        }
        notificationRepository
                .findWithRecipient(event.notificationId())
                .ifPresent(notification -> messagingTemplate.convertAndSendToUser(
                        notification.recipient().ref().key(),
                        SocketDestination.USER_NOTIFICATIONS,
                        notificationMapper.toVM(notification)));
    }
}
