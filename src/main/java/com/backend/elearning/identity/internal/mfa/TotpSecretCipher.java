package com.backend.elearning.identity.internal.mfa;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.AccountRef;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Encrypts TOTP secrets for the database. A value only works for the account it was encrypted for. */
@Slf4j
@Component
public class TotpSecretCipher {

    private static final String KEY_ALGORITHM = "AES";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKey key;

    public TotpSecretCipher(MfaProperties properties) {
        this.key = new SecretKeySpec(Base64.getDecoder().decode(properties.encryptionKey()), KEY_ALGORITHM);
    }

    public String encrypt(byte[] secret, AccountRef account) {
        byte[] nonce = new byte[NONCE_BYTES];
        secureRandom.nextBytes(nonce);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce, account).doFinal(secret);
            return Base64.getEncoder()
                    .encodeToString(ByteBuffer.allocate(NONCE_BYTES + encrypted.length)
                            .put(nonce)
                            .put(encrypted)
                            .array());
        } catch (GeneralSecurityException ex) {
            throw failed("encrypted", account, ex);
        }
    }

    public byte[] decrypt(String encrypted, AccountRef account) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            ByteBuffer buffer =
                    ByteBuffer.wrap(Base64.getDecoder().decode(encrypted)).get(nonce);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);
            return cipher(Cipher.DECRYPT_MODE, nonce, account).doFinal(ciphertext);
        } catch (GeneralSecurityException | IllegalArgumentException | BufferUnderflowException ex) {
            throw failed("decrypted", account, ex);
        }
    }

    private Cipher cipher(int mode, byte[] nonce, AccountRef account) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(account.key().getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    // Logged here, because the exception handler does not log application errors.
    private ApplicationException failed(String action, AccountRef account, Exception cause) {
        log.error("The TOTP secret of {} could not be {}: {}", account.key(), action, cause.toString());
        return new ApplicationException(ErrorCode.UNCATEGORIZED);
    }
}
