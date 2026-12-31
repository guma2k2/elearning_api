package com.backend.elearning.identity.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The addresses of the websites. Each one signs in the accounts of one role only (spec 020). */
@Validated
@ConfigurationProperties("ui")
public record SignInSites(
        @Pattern(regexp = ORIGIN, message = "UI_URL " + ORIGIN_EXPECTED)
        String url,

        @Pattern(regexp = ORIGIN, message = "UI_INSTRUCTOR_URL " + ORIGIN_EXPECTED)
        String instructorUrl,

        @Pattern(regexp = ORIGIN, message = "UI_ADMIN_URL " + ORIGIN_EXPECTED)
        String adminUrl) {

    /** The website sends the address that the browser opened, because the API is only called by its server. */
    public static final String HEADER = "X-Site-Origin";

    private static final String ORIGIN = "https?://[^/?#\\s]+";
    private static final String ORIGIN_EXPECTED = "must be an address without a path, such as https://example.com";

    @AssertTrue(message = "UI_URL, UI_INSTRUCTOR_URL and UI_ADMIN_URL must be different")
    public boolean isEveryAddressDifferent() {
        return Stream.of(url, instructorUrl, adminUrl)
                        .map(address -> address.toLowerCase(Locale.ROOT))
                        .distinct()
                        .count()
                == 3;
    }

    /** The role that can sign in on the site with this address. */
    public ERole requireRole(@Nullable String origin) {
        if (url.equalsIgnoreCase(origin)) {
            return ERole.ROLE_STUDENT;
        }
        if (instructorUrl.equalsIgnoreCase(origin)) {
            return ERole.ROLE_INSTRUCTOR;
        }
        if (adminUrl.equalsIgnoreCase(origin)) {
            return ERole.ROLE_ADMIN;
        }
        throw new ApplicationException(ErrorCode.INVALID_SITE);
    }
}
