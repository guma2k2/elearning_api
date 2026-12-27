package com.backend.elearning.notification.internal;

import java.util.List;

/** The content of one email. The values come from people, so they are only shown as text. */
public record NotificationMail(String subject, List<Line> lines, String link) {

    public record Line(String label, String value) {}
}
