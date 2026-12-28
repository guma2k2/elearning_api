package com.backend.elearning.identity.model;

import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.userdetails.UserDetails;

/** What students and staff users have in common for MFA. */
public interface MfaAccount extends UserDetails {

    AccountRef ref();

    Locale getLanguage();

    /** Null when no setup was ever started, or MFA was turned off. */
    @Nullable
    TotpSettings getTotp();

    void setTotp(@Nullable TotpSettings totp);

    default boolean isMfaOn() {
        return getTotp() != null && getTotp().confirmedAt() != null;
    }
}
