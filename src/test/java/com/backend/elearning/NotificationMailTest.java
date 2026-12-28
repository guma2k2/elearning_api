package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.notification.internal.NotificationSavedEvent;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What the emails look like, with links that are not configured (spec 015, rules 29 and 30). */
class NotificationMailTest extends NotificationApiTest {

    private static final Locale VIETNAMESE = Locale.of("vi");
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

    @Test
    void everyTypeIsInTheLanguageOfTheRecipient() throws Exception {
        for (String email : List.of(owner, otherInstructor)) {
            updateStaff(email, user -> user.setLanguage(VIETNAMESE));
        }
        updateStaff(otherInstructor, user -> user.setRole(ERole.ROLE_ADMIN));
        speakVietnamese(student);
        speakVietnamese(enrolledStudent);

        pay(placeOrder(null, courseId), PAID);
        Long question = ask("Question");
        answerAsStaff(as(owner, "INSTRUCTOR"), question, "Answer");
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        refuse(admin, "Too short");
        receive("no code", 1_000_000);
        waitUntilEventsAreHandled();

        String title = courseTitle();
        expectMail(mails.to(student).getFirst(), "vi", "Đơn hàng của bạn đã hoàn tất", "Khóa học", title);
        expectMail(mails.to(owner).getFirst(), "vi", "Câu hỏi mới trong " + title, "Người viết", "Question");
        expectMail(mails.to(enrolledStudent).getFirst(), "vi", "Câu trả lời mới trong " + title, "Nội dung", "Answer");
        expectMail(mails.to(owner).getLast(), "vi", "Khóa học của bạn bị từ chối: " + title, "Lý do", "Too short");
        // Each admin gets their own language.
        expectMail(mails.to(otherInstructor).getFirst(), "vi", "Có giao dịch cần xử lý", "Số tiền", "1.000.000 VND");
        expectMail(
                mails.to(admin().getEmail()).getFirst(),
                "en",
                "A transaction has to be handled",
                "Amount",
                "1,000,000 VND");
    }

    @Test
    void theLanguageAtTheTimeOfSendingCounts() throws Exception {
        ask("Question");
        waitUntilEventsAreHandled();
        Long notification = jdbcTemplate.queryForObject(
                "select max(id) from notification where user_id = ?",
                Long.class,
                findStaff(owner).getId());

        updateStaff(owner, user -> user.setLanguage(VIETNAMESE));
        transaction.executeWithoutResult(
                _ -> eventPublisher.publishEvent(new NotificationSavedEvent(notification, true, false)));
        waitUntilEventsAreHandled();

        assertThat(mails.to(owner))
                .extracting(FakeMailSender.Mail::subject)
                .containsExactly("New question in " + courseTitle(), "Câu hỏi mới trong " + courseTitle());
    }

    private void speakVietnamese(String email) {
        transaction.executeWithoutResult(_ -> findStudent(email).setLanguage(VIETNAMESE));
    }

    private String courseTitle() {
        return entityManager.find(Course.class, courseId).getTitle();
    }

    private static void expectMail(FakeMailSender.Mail mail, String language, String subject, String... texts) {
        assertThat(mail.subject()).isEqualTo(subject);
        // Thymeleaf writes ??key?? for a missing text.
        assertThat(mail.html())
                .contains("lang=\"%s\"".formatted(language), subject)
                .contains(texts)
                .contains(language.equals("vi") ? "Mở trang web" : "Open the website")
                .doesNotContain("??", "th:");
    }
}
