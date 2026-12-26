package com.backend.elearning.identity.service;

import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.internal.CurrentStaff;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.PasswordPolicy;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The password policy and the login lockout that admins set. A group that was never saved has its default values. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SecuritySettingsService {

    SettingStore settingStore;

    public PasswordPolicy getPasswordPolicy() {
        return settingStore
                .find(SettingGroup.PASSWORD_POLICY, PasswordPolicy.class)
                .orElse(PasswordPolicy.DEFAULT);
    }

    public PasswordPolicy changePasswordPolicy(PasswordPolicy policy) {
        settingStore.save(SettingGroup.PASSWORD_POLICY, policy, CurrentStaff.id());
        return policy;
    }

    public AccountLockout getAccountLockout() {
        return settingStore
                .find(SettingGroup.ACCOUNT_LOCKOUT, AccountLockout.class)
                .orElse(AccountLockout.DEFAULT);
    }

    public AccountLockout changeAccountLockout(AccountLockout lockout) {
        settingStore.save(SettingGroup.ACCOUNT_LOCKOUT, lockout, CurrentStaff.id());
        return lockout;
    }
}
