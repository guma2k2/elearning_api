package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.MfaEnabledEvent;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.mfa.Base32Encoder;
import com.backend.elearning.identity.internal.mfa.MfaChallenge;
import com.backend.elearning.identity.internal.mfa.MfaChallengeStore;
import com.backend.elearning.identity.internal.mfa.OtpauthUri;
import com.backend.elearning.identity.internal.mfa.TotpCodes;
import com.backend.elearning.identity.internal.mfa.TotpSecretCipher;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.TotpSettings;
import com.backend.elearning.identity.model.TotpSetupVM;
import com.backend.elearning.identity.model.UserVm;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything that uses or changes the authenticator app of an account. The account is always locked first, and must not
 * have been loaded earlier in the same request: the locking query would then return the older state.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TotpService {

    static final int SECRET_BYTES = 20;

    SecureRandom secureRandom = new SecureRandom();
    StudentRepository studentRepository;
    UserRepository userRepository;
    TotpSecretCipher totpSecretCipher;
    MfaChallengeStore mfaChallengeStore;
    LoginSessionService loginSessionService;
    PasswordEncoder passwordEncoder;
    ApplicationEventPublisher eventPublisher;

    /** Replaces an earlier setup. MFA stays off until the new secret is confirmed. */
    @Transactional
    public TotpSetupVM startSetup(AccountRef ref, String currentPassword) {
        MfaAccount account = lockLoggedIn(ref);
        requireMfaOff(account);
        requirePassword(account, currentPassword);
        byte[] secret = new byte[SECRET_BYTES];
        secureRandom.nextBytes(secret);
        account.setTotp(TotpSettings.startSetup(totpSecretCipher.encrypt(secret, ref), Instant.now()));
        String readableSecret = Base32Encoder.encode(secret);
        return new TotpSetupVM(readableSecret, OtpauthUri.of(account.getUsername(), readableSecret));
    }

    /** Turns MFA on and ends the other sessions, which may belong to someone who knows the password. */
    @Transactional
    public void confirmSetup(AccountRef ref, String code) {
        MfaAccount account = lockLoggedIn(ref);
        Instant now = Instant.now();
        requireSetup(account, now);
        useCode(account, code);
        account.setTotp(account.getTotp().confirm(now));
        loginSessionService.endOthers();
        eventPublisher.publishEvent(new MfaEnabledEvent(ref));
    }

    @Transactional
    public void turnOff(AccountRef ref, String currentPassword, String code) {
        MfaAccount account = lockLoggedIn(ref);
        requireMfaOn(account);
        requirePassword(account, currentPassword);
        useCode(account, code);
        account.setTotp(null);
    }

    /** For an owner who lost their phone. Ends every session, because the phone may have been stolen. */
    @Transactional
    public void remove(AccountRef ref) {
        MfaAccount account = lock(ref).orElseThrow(() -> notFound(ref));
        requireMfaOn(account);
        account.setTotp(null);
        switch (ref.type()) {
            case STUDENT -> loginSessionService.endAllOfStudent(ref.id());
            case STAFF -> loginSessionService.endAllOfStaff(ref.id());
        }
    }

    @Transactional(readOnly = true)
    public String findOwnerEmail(AccountRef ref) {
        Optional<? extends MfaAccount> account = switch (ref.type()) {
            case STUDENT -> studentRepository.findById(ref.id());
            case STAFF -> userRepository.findById(ref.id());
        };
        return account.orElseThrow(() -> notFound(ref)).getUsername();
    }

    /** Creates the session of a login whose challenge and code are both still valid. */
    @Transactional
    public AuthenticationVm finishLogin(String challengeId, MfaChallenge challenge, String code, ClientDevice device) {
        MfaAccount account =
                lock(challenge.account()).orElseThrow(() -> new ApplicationException(ErrorCode.AUTH_ERROR));
        requireUnchanged(account, challenge);
        useCode(account, code);
        // Another request may have used the challenge with a different code while this one waited for the lock.
        if (!mfaChallengeStore.delete(challengeId)) {
            throw new ApplicationException(ErrorCode.MFA_CHALLENGE_EXPIRED);
        }
        String token = loginSessionService.openWithCode(account, device);
        return new AuthenticationVm(token, UserVm.fromAccount(account));
    }

    static void requireMfaOff(MfaAccount account) {
        if (account.isMfaOn()) {
            throw new ApplicationException(ErrorCode.MFA_ALREADY_ENABLED);
        }
    }

    static void requireMfaOn(MfaAccount account) {
        if (!account.isMfaOn()) {
            throw new ApplicationException(ErrorCode.MFA_NOT_ENABLED);
        }
    }

    static void requireSetup(MfaAccount account, Instant now) {
        requireMfaOff(account);
        if (account.getTotp() == null || !account.getTotp().canBeConfirmed(now)) {
            throw new ApplicationException(ErrorCode.MFA_NOT_ENABLED);
        }
    }

    private void requirePassword(MfaAccount account, String currentPassword) {
        if (!passwordEncoder.matches(currentPassword, account.getPassword())) {
            throw new ApplicationException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
    }

    private void requireUnchanged(MfaAccount account, MfaChallenge challenge) {
        if (!account.getUsername().equals(challenge.email())) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        if (!account.isEnabled()) {
            throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (challenge.dependsOnOtherPasswordThan(account)) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        if (!account.isMfaOn() || !account.getTotp().confirmedAt().equals(challenge.mfaConfirmedAt())) {
            throw new ApplicationException(ErrorCode.MFA_CHALLENGE_EXPIRED);
        }
    }

    /** Makes the code unusable for the next request. The caller must have locked the account. */
    private void useCode(MfaAccount account, String code) {
        TotpSettings totp = account.getTotp();
        byte[] secret = totpSecretCipher.decrypt(totp.secretEncrypted(), account.ref());
        long step = TotpCodes.findStep(secret, code, Instant.now(), totp.lastUsedStep())
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_CODE));
        account.setTotp(totp.withLastUsedStep(step));
    }

    private static ApplicationException notFound(AccountRef ref) {
        ErrorCode errorCode = switch (ref.type()) {
            case STUDENT -> ErrorCode.STUDENT_NOT_FOUND;
            case STAFF -> ErrorCode.USER_NOT_FOUND;
        };
        return new ApplicationException(errorCode, ref.id());
    }

    // Missing only when the account was deleted after its token was checked.
    private MfaAccount lockLoggedIn(AccountRef ref) {
        return lock(ref).orElseThrow(() -> new ApplicationException(ErrorCode.UNAUTHORIZED));
    }

    private Optional<? extends MfaAccount> lock(AccountRef account) {
        return switch (account.type()) {
            case STUDENT -> studentRepository.findByIdForUpdate(account.id());
            case STAFF -> userRepository.findByIdForUpdate(account.id());
        };
    }
}
