package com.backend.elearning.identity.internal.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class TotpSecretCipherTest {

    private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final AccountRef STUDENT = new AccountRef(AccountType.STUDENT, 5L);

    private final TotpSecretCipher cipher = cipherWithKeyOf('a');

    @Test
    void decryptsWhatItEncrypted() {
        assertThat(cipher.decrypt(cipher.encrypt(SECRET, STUDENT), STUDENT)).isEqualTo(SECRET);
    }

    @Test
    void theStoredValueDoesNotContainTheSecret() {
        byte[] stored = Base64.getDecoder().decode(cipher.encrypt(SECRET, STUDENT));

        // The random nonce, the encrypted secret and the authentication tag.
        assertThat(stored).hasSize(12 + SECRET.length + 16);
        assertThat(new String(stored, StandardCharsets.ISO_8859_1))
                .doesNotContain(new String(SECRET, StandardCharsets.ISO_8859_1));
    }

    @Test
    void theSameSecretIsNeverStoredTheSameWay() {
        assertThat(cipher.encrypt(SECRET, STUDENT)).isNotEqualTo(cipher.encrypt(SECRET, STUDENT));
    }

    @Test
    void aSecretCopiedToAnotherAccountDoesNotWork() {
        String encrypted = cipher.encrypt(SECRET, STUDENT);

        assertFails(() -> cipher.decrypt(encrypted, new AccountRef(AccountType.STAFF, 5L)));
        assertFails(() -> cipher.decrypt(encrypted, new AccountRef(AccountType.STUDENT, 6L)));
    }

    @Test
    void aSecretEncryptedWithAnotherKeyDoesNotWork(CapturedOutput output) {
        String encrypted = cipherWithKeyOf('b').encrypt(SECRET, STUDENT);

        assertFails(() -> cipher.decrypt(encrypted, STUDENT));

        // The only trace of the cause, because the exception handler does not log application errors.
        assertThat(output).contains("student:5").doesNotContain(encrypted);
    }

    @Test
    void aDamagedValueDoesNotWork() {
        assertFails(() -> cipher.decrypt("not base64!", STUDENT));
        assertFails(() -> cipher.decrypt("c2hvcnQ=", STUDENT));
    }

    private static TotpSecretCipher cipherWithKeyOf(char filler) {
        byte[] key = String.valueOf(filler).repeat(32).getBytes(StandardCharsets.US_ASCII);
        return new TotpSecretCipher(new MfaProperties(Base64.getEncoder().encodeToString(key)));
    }

    private static void assertFails(ThrowingCallable decryption) {
        assertThatThrownBy(decryption)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNCATEGORIZED));
    }
}
