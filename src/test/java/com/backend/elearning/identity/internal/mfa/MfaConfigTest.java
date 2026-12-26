package com.backend.elearning.identity.internal.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** The application must not start with a key that cannot protect the secrets. */
@ExtendWith(OutputCaptureExtension.class)
class MfaConfigTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(MfaConfig.class);

    @Test
    void startsWithAKeyOf32Bytes() {
        runner.withPropertyValues("mfa.encryption-key=" + keyOf(32))
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void doesNotStartWithoutAKey() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 16, 31, 33})
    void doesNotStartWithAKeyOfTheWrongLength(int bytes) {
        runner.withPropertyValues("mfa.encryption-key=" + keyOf(bytes))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void doesNotStartWithAKeyThatIsNotBase64() {
        runner.withPropertyValues("mfa.encryption-key=" + "!".repeat(44))
                .run(context -> assertThat(context).hasFailed());
    }

    /** Spring prints rejected values at startup, and a key with a small mistake is still worth protecting. */
    @Test
    void doesNotPrintARejectedKey(CapturedOutput output) {
        SpringApplication application = new SpringApplication(MfaConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        assertThat(catchThrowable(() -> application.run("--mfa.encryption-key=" + keyOf(31))))
                .isNotNull();

        assertThat(output).contains("MFA_ENCRYPTION_KEY").doesNotContain(keyOf(31));
    }

    private static String keyOf(int bytes) {
        return Base64.getEncoder().encodeToString(new byte[bytes]);
    }
}
