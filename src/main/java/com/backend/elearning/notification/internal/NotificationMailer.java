package com.backend.elearning.notification.internal;

import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.notification.model.Notification;
import com.backend.elearning.notification.service.MailService;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/**
 * Sends a new notification by email, to the address and in the language that the account has now. A failed email is not
 * sent again.
 */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationMailer {

    NotificationRepository notificationRepository;
    NotificationMapper notificationMapper;
    NotificationMailWriter notificationMailWriter;
    MailService mailService;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(NotificationSavedEvent event) {
        if (!event.email()) {
            return;
        }
        notificationRepository.findWithRecipient(event.notificationId()).ifPresent(this::send);
    }

    private void send(Notification notification) {
        MfaAccount recipient = notification.recipient();
        NotificationMail mail = notificationMailWriter.write(
                notification.getType(),
                notificationMapper.readData(notification),
                recipient.ref().type(),
                recipient.getLanguage());
        mailService.sendTemplatedEmail(
                recipient.getUsername(),
                recipient.getLanguage(),
                mail.subject(),
                MailConstant.Template.NOTIFICATION,
                Map.of(
                        MailConstant.Variable.HEADING, mail.subject(),
                        MailConstant.Variable.LINES, mail.lines(),
                        MailConstant.Variable.LINK, mail.link()));
    }
}
