package com.backend.elearning.identity.internal.mfa;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Base32 of RFC 4648 without padding, the format in which authenticator apps accept a secret. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Base32Encoder {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int BITS_PER_CHARACTER = 5;
    private static final int CHARACTER_MASK = 0x1F;
    private static final int BYTE_MASK = 0xFF;

    public static String encode(byte[] data) {
        StringBuilder encoded = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte value : data) {
            // Bits that were already written are shifted out at the top.
            buffer = buffer << Byte.SIZE | value & BYTE_MASK;
            bits += Byte.SIZE;
            while (bits >= BITS_PER_CHARACTER) {
                bits -= BITS_PER_CHARACTER;
                encoded.append(ALPHABET.charAt(buffer >> bits & CHARACTER_MASK));
            }
        }
        if (bits > 0) {
            encoded.append(ALPHABET.charAt(buffer << BITS_PER_CHARACTER - bits & CHARACTER_MASK));
        }
        return encoded.toString();
    }
}
