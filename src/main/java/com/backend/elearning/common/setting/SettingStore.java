package com.backend.elearning.common.setting;

import com.backend.elearning.common.util.UtcClock;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Settings that admins change while the application runs. The module that uses a group defines its record. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SettingStore {

    SettingRepository settingRepository;
    JsonMapper jsonMapper;

    /** Empty until the group is saved for the first time. */
    @Transactional(readOnly = true)
    public <T> Optional<T> find(SettingGroup group, Class<T> type) {
        return settingRepository.findById(group).map(setting -> jsonMapper.readValue(setting.getValue(), type));
    }

    @Transactional
    public void save(SettingGroup group, Object value, Long adminId) {
        settingRepository.upsert(group.name(), jsonMapper.writeValueAsString(value), adminId, UtcClock.read());
    }
}
