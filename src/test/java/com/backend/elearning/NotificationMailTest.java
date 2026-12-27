package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What the emails look like, with links that are not configured (spec 015, rules 29 and 30). */
class NotificationMailTest extends NotificationApiTest {

    private static final String HOME_PAGE = "href=\"http://localhost:3000\"";

    @Test
    void theButtonOfEveryTypeOpensTheHomePage() throws Exception {
        updateStaff(otherInstructor, user -> user.setRole(ERole.ROLE_ADMIN));
        pay(placeOrder(null, courseId), PAID);
        Long question = ask("Question");
        answerAsStaff(as(owner, "INSTRUCTOR"), question, "Answer");
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        approve(admin);
        receive("no code", PRICE);

        List<FakeMailSender.Mail> sent = List.of(
                mails.to(student).getFirst(),
                mails.to(enrolledStudent).getFirst(),
                mails.to(owner).getFirst(),
                mails.to(owner).getLast(),
                mails.to(otherInstructor).getFirst());

        assertThat(sent).extracting(FakeMailSender.Mail::subject).doesNotHaveDuplicates();
        assertThat(sent).allSatisfy(mail -> assertThat(mail.html()).containsOnlyOnce(HOME_PAGE));
    }

    @Test
    void contentOfPeopleIsShownAsText() throws Exception {
        updateCourse(course -> {
            course.setTitle("<script>\r\nBcc: x@example.com " + course.getId());
            course.setStatus(CourseStatus.UNDER_REVIEW);
        });
        refuse(admin, "<img src=x>");
        waitUntilEventsAreHandled();

        assertThat(mails.to(owner)).singleElement().satisfies(mail -> {
            assertThat(mail.subject())
                    .contains("<script> Bcc: x@example.com " + courseId)
                    .doesNotContain("\r", "\n");
            assertThat(mail.html()).contains("&lt;script&gt;", "&lt;img").doesNotContain("<script", "<img");
        });
    }

    @Test
    void anEmailAboutMoneySaysWhichMoney() throws Exception {
        UUID order = placeOrder(null, courseId);
        receive(codeOf(order), 150_000);

        assertThat(mails.to(admin().getEmail()))
                .singleElement()
                .satisfies(mail -> assertThat(mail.html())
                        .contains(
                                "200,000 VND",
                                order.toString(),
                                payment(order).getId().toString()));
    }
}
