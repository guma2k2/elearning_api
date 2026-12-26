package com.backend.elearning.identity.internal.mfa;

import java.nio.charset.StandardCharsets;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.web.util.UriUtils;

/** The address that authenticator apps read from a QR code. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OtpauthUri {

    private static final String ISSUER = "Elearning";
    private static final String FORMAT = "otpauth://totp/%1$s:%2$s?secret=%3$s&issuer=%1$s";

    public static String of(String email, String base32Secret) {
        return FORMAT.formatted(ISSUER, UriUtils.encode(email, StandardCharsets.UTF_8), base32Secret);
    }
}
