package com.backend.elearning.notification.internal;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.web.util.UriUtils;

/** Where the buttons of the emails lead to. A link can contain placeholders such as {@code {course_id}}. */
@ConfigurationProperties("ui.links")
public record NotificationLinks(
        String myCourses,
        String studentQuestion,
        String instructorQuestion,
        String instructorCourse,
        String adminPayments) {

    /** The value is encoded, because slugs of old courses can contain accented letters and brackets. */
    static String fill(String link, String placeholder, Object value) {
        return link.replace(placeholder, UriUtils.encode(value.toString(), StandardCharsets.UTF_8));
    }
}
