package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.identity.internal.mfa.MfaChallenge;
import com.backend.elearning.identity.internal.mfa.MfaChallengeStore;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.MfaVerifyVM;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The login of accounts with MFA on: first a challenge, then a session once the code is correct. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MfaLoginService {

    MfaChallengeStore mfaChallengeStore;
    TotpService totpService;
    RateLimiter rateLimiter;

    /** The account must be the one the password was checked against. */
    public AuthenticationVm challengeAfterPassword(MfaAccount account) {
        return AuthenticationVm.withChallenge(mfaChallengeStore.issue(MfaChallenge.afterPassword(account)));
    }

    public AuthenticationVm challengeAfterProvider(MfaAccount account) {
        return AuthenticationVm.withChallenge(mfaChallengeStore.issue(MfaChallenge.afterProvider(account)));
    }

    public AuthenticationVm verify(MfaVerifyVM request, ClientDevice device) {
        MfaChallenge challenge = mfaChallengeStore
                .find(request.challengeId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.MFA_CHALLENGE_EXPIRED));
        // Counted per account, because someone who knows the password can get any number of challenges.
        String subject = challenge.account().key();
        rateLimiter.consume(RateLimitRule.MFA_LOGIN, subject);
        AuthenticationVm loggedIn = totpService.finishLogin(request.challengeId(), challenge, request.code(), device);
        rateLimiter.reset(RateLimitRule.MFA_LOGIN, subject);
        return loggedIn;
    }
}
