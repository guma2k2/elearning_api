package com.backend.elearning.notification.service;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.notification.model.NotificationSettings;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The switches that admins set. Everything is on until they are saved for the first time. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationSettingsService {

    SettingStore settingStore;
    UserService userService;

    public NotificationSettings getSettings() {
        return settingStore
                .find(SettingGroup.NOTIFICATION, NotificationSettings.class)
                .orElse(NotificationSettings.DEFAULT);
    }

    public NotificationSettings changeSettings(NotificationSettings settings) {
        Long adminId = userService.getByEmail(SecurityUtils.currentUserEmail()).getId();
        settingStore.save(SettingGroup.NOTIFICATION, settings, adminId);
        return settings;
    }
}
