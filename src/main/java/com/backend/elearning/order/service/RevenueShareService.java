package com.backend.elearning.order.service;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.order.model.RevenueShare;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The share that admins set. It has its default value until it is saved for the first time. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RevenueShareService {

    SettingStore settingStore;
    UserService userService;

    public RevenueShare getShare() {
        return settingStore.find(SettingGroup.REVENUE_SHARE, RevenueShare.class).orElse(RevenueShare.DEFAULT);
    }

    public RevenueShare changeShare(RevenueShare share) {
        Long adminId = userService.getByEmail(SecurityUtils.currentUserEmail()).getId();
        settingStore.save(SettingGroup.REVENUE_SHARE, share, adminId);
        return share;
    }
}
