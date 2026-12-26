package com.backend.elearning.identity.model;

/**
 * The only response that contains the secret.
 *
 * @param secret in Base32, for typing it into the app
 * @param otpauthUri for a QR code
 */
public record TotpSetupVM(String secret, String otpauthUri) {}
