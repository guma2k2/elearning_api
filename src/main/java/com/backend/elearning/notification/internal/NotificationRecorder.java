package com.backend.elearning.notification.internal;

import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.notification.model.NotificationChannels;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import com.backend.elearning.notification.service.NotificationSettingsService;
import java.time.Instant;
import java.util.Collection;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Saves one notification for each active recipient. Each new one is sent after the transaction.
 *
 * <p>The listeners of this module have no transaction of their own. A listener with one holds its database connection
 * while it needs a second one to complete its event, so an event for many admins would use up all connections.
 */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationRecorder {

    NotificationRepository notificationRepository;
    NotificationSettingsService notificationSettingsService;
    JsonMapper jsonMapper;
    ApplicationEventPublisher eventPublisher;

    @Transactional
    public void record(
            NotificationType type,
            String eventKey,
            NotificationData data,
            Collection<? extends MfaAccount> recipients) {
        NotificationChannels channels =
                notificationSettingsService.getSettings().channelsOf(type);
        if (!channels.email() && !channels.realtime()) {
            return;
        }
        String json = jsonMapper.writeValueAsString(data);
        Instant now = UtcClock.read();
        // Only a new row is sent, so an event that is handled again sends nothing.
        recipients.stream()
                .filter(MfaAccount::isEnabled)
                .forEach(recipient -> notificationRepository
                        .insertIfNew(recipient.ref(), type.name(), eventKey, json, channels.realtime(), now)
                        .ifPresent(id -> eventPublisher.publishEvent(
                                new NotificationSavedEvent(id, channels.email(), channels.realtime()))));
    }
}
