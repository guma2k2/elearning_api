package com.backend.elearning.identity.internal.mfa;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.MfaAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;

/**
 * What the first login step proved, and what must not have changed since.
 *
 * @param mfaConfirmedAt tells whether MFA was turned off since, also when it was turned on again
 * @param passwordFingerprint null for Google and GitHub logins, which do not depend on the password
 */
public record MfaChallenge(
        AccountRef account,
        String email,
        Instant mfaConfirmedAt,
        @Nullable String passwordFingerprint) {

    private static final String FINGERPRINT_ALGORITHM = "SHA-256";

    public static MfaChallenge afterPassword(MfaAccount account) {
        return of(account, fingerprint(account.getPassword()));
    }

    public static MfaChallenge afterProvider(MfaAccount account) {
        return of(account, null);
    }

    public boolean dependsOnOtherPasswordThan(MfaAccount account) {
        return passwordFingerprint != null && !passwordFingerprint.equals(fingerprint(account.getPassword()));
    }

    private static MfaChallenge of(MfaAccount account, @Nullable String passwordFingerprint) {
        return new MfaChallenge(
                account.ref(), account.getUsername(), account.getTotp().confirmedAt(), passwordFingerprint);
    }

    // The stored hash itself stays in the database, because it could be used to guess the password.
    private static String fingerprint(String passwordHash) {
        try {
            byte[] digest = MessageDigest.getInstance(FINGERPRINT_ALGORITHM)
                    .digest(passwordHash.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException _) {
            throw new ApplicationException(ErrorCode.UNCATEGORIZED);
        }
    }
}
