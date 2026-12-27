package com.backend.elearning.learning.internal;

import java.security.SecureRandom;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Creates certificate codes. Anyone with a code can see the certificate, so they must not be guessable. */
@Component
public class CertificateCodes {

    /** Without 0, O, 1 and I, which are easy to mistype. */
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private static final int LENGTH = 16;

    private final SecureRandom secureRandom = new SecureRandom();

    public String create() {
        return secureRandom
                .ints(LENGTH, 0, ALPHABET.length())
                .mapToObj(index -> String.valueOf(ALPHABET.charAt(index)))
                .collect(Collectors.joining());
    }
}
