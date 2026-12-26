package com.backend.elearning.identity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The authenticator app of an account. An account that never started a setup has none.
 *
 * @param confirmedAt when MFA was turned on, null while the setup is not confirmed
 * @param lastUsedStep the time step of the last accepted code, so no code works twice
 */
@Embeddable
public record TotpSettings(
        @Column(name = "totp_secret_encrypted") String secretEncrypted,
        @Column(name = "totp_setup_started_at") Instant setupStartedAt,
        @Nullable @Column(name = "totp_confirmed_at") Instant confirmedAt,
        @Nullable @Column(name = "totp_last_used_step") Long lastUsedStep) {

    private static final Duration SETUP_LIFETIME = Duration.ofMinutes(15);

    public static TotpSettings startSetup(String secretEncrypted, Instant now) {
        return new TotpSettings(secretEncrypted, now, null, null);
    }

    public boolean canBeConfirmed(Instant now) {
        return confirmedAt == null && now.isBefore(setupStartedAt.plus(SETUP_LIFETIME));
    }

    public TotpSettings confirm(Instant now) {
        return new TotpSettings(secretEncrypted, setupStartedAt, now, lastUsedStep);
    }

    public TotpSettings withLastUsedStep(long step) {
        return new TotpSettings(secretEncrypted, setupStartedAt, confirmedAt, step);
    }
}
