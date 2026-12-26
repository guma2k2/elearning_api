package com.backend.elearning.identity.internal.mfa;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.stream.LongStream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** The time-based codes of RFC 6238, with the defaults of Google Authenticator. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TotpCodes {

    public static final String CODE_PATTERN = "[0-9]{6}";

    private static final String ALGORITHM = "HmacSHA1";
    private static final long STEP_SECONDS = 30;
    private static final int ALLOWED_STEPS_AWAY = 1;
    private static final int CODE_LIMIT = 1_000_000;
    private static final String CODE_FORMAT = "%06d";
    private static final int OFFSET_MASK = 0x0F;

    public static long stepAt(Instant time) {
        return Math.floorDiv(time.getEpochSecond(), STEP_SECONDS);
    }

    public static String codeAt(byte[] secret, long step) {
        byte[] hash = hash(secret, step);
        // The last four bits of the hash say where the code starts (RFC 4226, section 5.3).
        int offset = hash[hash.length - 1] & OFFSET_MASK;
        int number = ByteBuffer.wrap(hash).getInt(offset) & Integer.MAX_VALUE;
        return CODE_FORMAT.formatted(number % CODE_LIMIT);
    }

    /** The time step of a correct code. Empty for a wrong code, and for one that is not newer than the last used. */
    public static OptionalLong findStep(byte[] secret, String code, Instant now, @Nullable Long lastUsedStep) {
        long current = stepAt(now);
        return LongStream.rangeClosed(current - ALLOWED_STEPS_AWAY, current + ALLOWED_STEPS_AWAY)
                .filter(step -> lastUsedStep == null || step > lastUsedStep)
                .filter(step -> isSame(codeAt(secret, step), code))
                .findFirst();
    }

    // Takes equally long for every wrong code, so the time does not tell how many digits were right.
    private static boolean isSame(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hash(byte[] secret, long step) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(step).array());
        } catch (NoSuchAlgorithmException | InvalidKeyException _) {
            throw new ApplicationException(ErrorCode.UNCATEGORIZED);
        }
    }
}
