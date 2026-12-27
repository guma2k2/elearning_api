package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The links of the emails when an admin has configured them (spec 015, rule 29). */
@TestPropertySource(
        properties = {
            "UI_LINK_STUDENT_QUESTION=https://example.com/learn/{course_slug}?question={question_id}",
            "UI_LINK_INSTRUCTOR_QUESTION=https://example.com/teach/{course_id}/{lecture_id}/{question_id}",
            "UI_LINK_ADMIN_PAYMENTS=https://example.com/admin/payments?list={kind}"
        })
class NotificationLinkTest extends NotificationApiTest {

    @Test
    void theLinkContainsTheValuesOfTheNotification() throws Exception {
        String accented = "lập-trình[1]-" + courseId;
        updateCourse(course -> course.setSlug(accented));
        Long question = ask("Question");
        answerAsStaff(as(owner, "INSTRUCTOR"), question, "Answer");
        receive("no code", PRICE);
        waitUntilEventsAreHandled();

        URI toStudent = link(enrolledStudent);
        assertThat(toStudent.toASCIIString())
                .isEqualTo("https://example.com/learn/l%E1%BA%ADp-tr%C3%ACnh%5B1%5D-" + courseId + "?question="
                        + question);
        assertThat(toStudent.getPath()).isEqualTo("/learn/" + accented);
        assertThat(link(owner))
                .hasToString("https://example.com/teach/%d/%d/%d".formatted(courseId, lectureId, question));
        assertThat(link(admin().getEmail())).hasToString("https://example.com/admin/payments?list=TRANSACTION");
    }

    private URI link(String email) {
        String html = mails.to(email).getFirst().html();
        int start = html.indexOf("href=\"") + "href=\"".length();
        return URI.create(html.substring(start, html.indexOf('"', start)));
    }
}
