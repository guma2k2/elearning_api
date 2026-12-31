package com.backend.elearning.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/** The addresses of the sites, read from the real configuration files (spec 020). */
class SignInSitesTest {

    private static final Map<String, Object> PRODUCTION = Map.of(
            "SPRING_PROFILES_ACTIVE", "prod",
            "UI_URL", "https://example.com",
            "UI_INSTRUCTOR_URL", "https://instructor.example.com",
            "UI_ADMIN_URL", "https://admin.example.com");

    @ParameterizedTest
    @CsvSource({
        "http://localhost:3000, ROLE_STUDENT",
        "HTTP://LocalHost:3000, ROLE_STUDENT",
        "http://instructor.localhost:3000, ROLE_INSTRUCTOR",
        "http://admin.localhost:3000, ROLE_ADMIN"
    })
    void eachSiteHasOneRole(String origin, ERole role) {
        contextWith(Map.of())
                .run(context -> assertThat(context.getBean(SignInSites.class).requireRole(origin))
                        .isEqualTo(role));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "http://localhost",
                "http://localhost:3001",
                "https://localhost:3000",
                "http://localhost:3000/",
                "http://other.localhost:3000",
                "http://127.0.0.1:3000"
            })
    void anyOtherAddressIsRefused(String origin) {
        contextWith(Map.of())
                .run(context -> assertThatThrownBy(
                                () -> context.getBean(SignInSites.class).requireRole(origin))
                        .isInstanceOfSatisfying(
                                ApplicationException.class,
                                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_SITE)));
    }

    @Test
    void productionUsesItsOwnAddresses() {
        contextWith(PRODUCTION)
                .run(context -> assertThat(context.getBean(SignInSites.class).requireRole("https://admin.example.com"))
                        .isEqualTo(ERole.ROLE_ADMIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UI_URL", "UI_INSTRUCTOR_URL", "UI_ADMIN_URL"})
    void productionDoesNotStartWithoutEveryAddress(String missing) {
        Map<String, Object> variables = new HashMap<>(PRODUCTION);
        variables.remove(missing);

        contextWith(variables)
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining(missing));
    }

    @ParameterizedTest
    @CsvSource({
        "https://EXAMPLE.com, must be different",
        "https://admin.example.com/, UI_ADMIN_URL must be an address without a path",
        "'', UI_ADMIN_URL must be an address without a path"
    })
    void theAppDoesNotStartWithAWrongAddress(String adminUrl, String message) {
        Map<String, Object> variables = new HashMap<>(PRODUCTION);
        variables.put("UI_ADMIN_URL", adminUrl);

        contextWith(variables)
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining(message));
    }

    private static ApplicationContextRunner contextWith(Map<String, Object> variables) {
        return new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment()
                        .getPropertySources()
                        .replace(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                new SystemEnvironmentPropertySource(
                                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables)))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(SignInSitesConfig.class);
    }
}
