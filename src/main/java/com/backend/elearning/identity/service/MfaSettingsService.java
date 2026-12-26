package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.TotpConfirmVM;
import com.backend.elearning.identity.model.TotpDisableVM;
import com.backend.elearning.identity.model.TotpSetupPostVM;
import com.backend.elearning.identity.model.TotpSetupVM;
import com.backend.elearning.identity.model.TotpStatusVM;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/**
 * The logged-in account's own MFA settings, and the removal by admins. All changes of the own settings count towards the
 * same attempt limit. Requests that do not fit the current state are refused before they are counted, and
 * {@link TotpService} checks the state again after locking.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MfaSettingsService {

    TotpService totpService;
    RateLimiter rateLimiter;

    public TotpStatusVM getStatus() {
        return new TotpStatusVM(currentAccount().isMfaOn());
    }

    public TotpSetupVM startSetup(TotpSetupPostVM request) {
        MfaAccount account = currentAccount();
        TotpService.requireMfaOff(account);
        countAttempt(account);
        TotpSetupVM setup = totpService.startSetup(account.ref(), request.currentPassword());
        resetAttempts(account);
        return setup;
    }

    public void confirmSetup(TotpConfirmVM request) {
        MfaAccount account = currentAccount();
        TotpService.requireSetup(account, Instant.now());
        countAttempt(account);
        totpService.confirmSetup(account.ref(), request.code());
        resetAttempts(account);
    }

    public void turnOff(TotpDisableVM request) {
        MfaAccount account = currentAccount();
        TotpService.requireMfaOn(account);
        countAttempt(account);
        totpService.turnOff(account.ref(), request.currentPassword(), request.code());
        resetAttempts(account);
    }

    /** Admins turn off their own MFA with their password and a code, so a stolen token is not enough. */
    public void removeFromOther(AccountRef account) {
        if (account.equals(currentAccount().ref())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        totpService.remove(account);
    }

    private void countAttempt(MfaAccount account) {
        rateLimiter.consume(RateLimitRule.MFA_SETTINGS, account.ref().key());
    }

    private void resetAttempts(MfaAccount account) {
        rateLimiter.reset(RateLimitRule.MFA_SETTINGS, account.ref().key());
    }

    // Loaded for this request when its token was checked.
    private static MfaAccount currentAccount() {
        return (MfaAccount) SecurityUtils.currentAccount();
    }
}
