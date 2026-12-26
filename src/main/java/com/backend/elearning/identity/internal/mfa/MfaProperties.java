package com.backend.elearning.identity.internal.mfa;

import jakarta.validation.constraints.AssertTrue;
import java.util.Base64;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The key is 32 bytes in Base64. The application does not start with any other value. */
@Validated
@ConfigurationProperties("mfa")
public record MfaProperties(@Nullable String encryptionKey) {

    private static final int KEY_BYTES = 32;

    // Not a constraint on the key itself, because Spring prints the rejected value at startup.
    @AssertTrue(message = "MFA_ENCRYPTION_KEY must be 32 bytes in Base64")
    public boolean isEncryptionKeyValid() {
        if (encryptionKey == null) {
            return false;
        }
        try {
            return Base64.getDecoder().decode(encryptionKey).length == KEY_BYTES;
        } catch (IllegalArgumentException _) {
            return false;
        }
    }
}
