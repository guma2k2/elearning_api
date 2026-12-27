package com.backend.elearning.notification.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/** Which environment variables change the links of the emails. */
class NotificationLinksTest {

    private static final String HOME = "https://learn.example.com";
    private static final String COURSES = "https://learn.example.com/courses";

    @Test
    void everyLinkIsTheHomePageUnlessItHasItsOwnVariable() {
        assertThat(linksWith(Map.of()))
                .isEqualTo(new NotificationLinks(
                        "http://localhost:3000",
                        "http://localhost:3000",
                        "http://localhost:3000",
                        "http://localhost:3000",
                        "http://localhost:3000"));
        assertThat(linksWith(Map.of("UI_URL", HOME))).isEqualTo(new NotificationLinks(HOME, HOME, HOME, HOME, HOME));
        assertThat(linksWith(Map.of("UI_URL", HOME, "UI_LINK_MY_COURSES", COURSES)))
                .isEqualTo(new NotificationLinks(COURSES, HOME, HOME, HOME, HOME));
    }

    private static NotificationLinks linksWith(Map<String, Object> variables) {
        NotificationLinks[] links = new NotificationLinks[1];
        new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment()
                        .getPropertySources()
                        .replace(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                new SystemEnvironmentPropertySource(
                                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables)))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(NotificationConfig.class)
                .run(context -> links[0] = context.getBean(NotificationLinks.class));
        return links[0];
    }
}
