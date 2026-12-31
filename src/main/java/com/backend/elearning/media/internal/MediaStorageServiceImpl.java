package com.backend.elearning.media.internal;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.media.model.MediaStorageSettings;
import com.backend.elearning.media.model.MediaStorageVM;
import com.backend.elearning.media.service.MediaStorageService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MediaStorageServiceImpl implements MediaStorageService {

    SettingStore settingStore;
    StoredMediaRepository mediaRepository;

    @Override
    @Transactional(readOnly = true)
    public MediaStorageSettings getSettings() {
        return settingStore
                .find(SettingGroup.MEDIA_STORAGE, MediaStorageSettings.class)
                .orElse(MediaStorageSettings.DEFAULT);
    }

    @Override
    @Transactional(readOnly = true)
    public MediaStorageVM getStorage() {
        return withUse(getSettings());
    }

    @Override
    @Transactional
    public MediaStorageVM changeSettings(MediaStorageSettings settings) {
        Long adminId = ((User) SecurityUtils.currentAccount()).getId();
        settingStore.save(SettingGroup.MEDIA_STORAGE, settings, adminId);
        return withUse(settings);
    }

    private MediaStorageVM withUse(MediaStorageSettings settings) {
        return new MediaStorageVM(settings.maxTotalGb(), settings.maxVideoMb(), mediaRepository.sumSizes());
    }
}
