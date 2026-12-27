package com.backend.elearning.notification.internal;

import com.backend.elearning.notification.model.Notification;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationVM;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationMapper {

    JsonMapper jsonMapper;

    public NotificationVM toVM(Notification notification) {
        return new NotificationVM(
                notification.getId(),
                notification.getType(),
                readData(notification),
                notification.getReadAt() != null,
                notification.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
    }

    public NotificationData readData(Notification notification) {
        return jsonMapper.readValue(
                notification.getData(), notification.getType().getDataType());
    }
}
