package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.course.api.CourseReviewResult;
import com.backend.elearning.course.api.CourseReviewedEvent;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.discussion.api.QuestionCreatedEvent;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.notification.internal.NotificationSavedEvent;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.payment.api.PaymentReviewStartedEvent;
import com.backend.elearning.payment.api.RefundRequiredEvent;
import com.backend.elearning.payment.api.TransactionUnmatchedEvent;
import com.backend.elearning.payment.model.ETransactionReason;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.events.core.EventSerializer;

/** Who is notified about what, on PostgreSQL (spec 015, part B). */
class NotificationTest extends NotificationApiTest {

    private static final int MAX_EVENT_LENGTH = 255;
    private static final int EXCERPT_LENGTH = 200;

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    @Autowired
    private EventSerializer eventSerializer;

    // --- Purchases

    @Test
    void theBuyerIsToldAboutTheNewCourses() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, PAID);

        Map<String, Object> course = Map.of("id", courseId.intValue(), "title", courseTitle(), "slug", slug);
        assertThat(studentData(student, PURCHASE_COMPLETED))
                .containsExactly(Map.of("order_id", order.toString(), "courses", List.of(course)));
        assertThat(mails.to(student))
                .singleElement()
                .satisfies(mail -> assertThat(mail.html()).contains(courseTitle(), order.toString()));
        assertThat(bell.list(admin())).isEmpty();
    }

    @Test
    void aFreeOrderIsAPurchaseToo() throws Exception {
        createRunningPromotion(100, courseId);
        UUID order = placeOrder(null, courseId);
        waitUntilEventsAreHandled();

        assertThat(studentData(student, PURCHASE_COMPLETED))
                .singleElement()
                .satisfies(data -> assertThat(data).containsEntry("order_id", order.toString()));
        assertThat(mails.to(student)).hasSize(1);
    }

    @Test
    void anOrderWithOnlyOwnedCoursesIsARefundAndNoPurchase() throws Exception {
        UUID order = placeOrder(null, courseId);
        transaction.executeWithoutResult(_ -> enroll(student));
        pay(order, PAID);

        assertThat(studentData(student, PURCHASE_COMPLETED)).isEmpty();
        assertThat(mails.to(student)).isEmpty();
        assertThat(bell.data(admin(), PAYMENT))
                .singleElement()
                .satisfies(data -> assertThat(data)
                        .containsEntry("kind", "REFUND")
                        .containsEntry("order_id", order.toString())
                        .containsEntry("amount", (int) PRICE));
    }

    // --- Questions and answers

    @Test
    void theOwnerIsToldAboutANewQuestion() throws Exception {
        String visible = "a".repeat(EXCERPT_LENGTH - 1) + "😀";
        Long question = ask(visible + "hidden");
        waitUntilEventsAreHandled();

        assertThat(staffData(owner, NEW_QUESTION)).containsExactly(questionData(question, visible));
        assertThat(mails.to(owner))
                .singleElement()
                .satisfies(mail -> assertThat(mail.html())
                        .contains(courseTitle(), "First lecture", TITLE, "Tran Thi B", visible)
                        .doesNotContain("hidden", enrolledStudent));
        assertThat(savedRows(findStudent(enrolledStudent).ref())).isZero();
        assertThat(savedRows(findStaff(otherInstructor).ref())).isZero();
    }

    @Test
    void theStudentWhoAskedIsToldAboutAnswersOfOthers() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(otherStudent));
        Long question = saveQuestion();
        answerAsStudent(otherStudent, question, "From a student");
        waitUntilEventsAreHandled();
        answerAsStaff(as(owner, "INSTRUCTOR"), question, "From the owner");
        waitUntilEventsAreHandled();

        assertThat(studentData(enrolledStudent, NEW_ANSWER))
                .extracting(data -> data.get("excerpt"), data -> data.get("actor_name"))
                .containsExactly(tuple("From the owner", "In Structor"), tuple("From a student", null));
        assertThat(mails.to(enrolledStudent)).hasSize(2);
        // They answered before, but only the student who asked is told.
        assertThat(savedRows(findStudent(otherStudent).ref())).isZero();
        assertThat(savedRows(findStaff(owner).ref())).isZero();
    }

    @Test
    void theOwnerIsToldWhenTheStudentWhoAskedWritesAgain() throws Exception {
        Long question = saveQuestion();
        answerAsStudent(enrolledStudent, question, "One more thing");
        waitUntilEventsAreHandled();

        assertThat(staffData(owner, NEW_ANSWER)).containsExactly(questionData(question, "One more thing"));
        assertThat(mails.to(owner)).hasSize(1);
        assertThat(savedRows(findStudent(enrolledStudent).ref())).isZero();
    }

    // --- Course reviews

    @Test
    void theOwnerIsToldTheResultOfEveryReview() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        refuse(admin, "No sound");
        waitUntilEventsAreHandled();
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        approve(admin);
        waitUntilEventsAreHandled();
        approve(admin);
        refuse(admin, "Copied content");
        waitUntilEventsAreHandled();

        assertThat(staffData(owner, COURSE_REVIEWED))
                .extracting(data -> data.get("result") + ": " + data.get("reason"))
                .containsExactly("TAKEN_DOWN: Copied content", "APPROVED: null", "REFUSED: No sound");
        assertThat(staffData(owner, COURSE_REVIEWED))
                .allSatisfy(data -> assertThat(data)
                        .containsEntry("course_id", courseId.intValue())
                        .containsEntry("course_title", courseTitle()));
        assertThat(mails.to(owner)).hasSize(3);
    }

    @Test
    void theOwnerIsNotToldAboutTheirOwnActions() throws Exception {
        mockMvc.perform(post("/api/v1/admin/courses/{id}/unpublish", courseId).with(as(owner, "INSTRUCTOR")))
                .andExpect(jsonPath("$.status").value("204"));
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        approve(as(owner, "ADMIN"));
        waitUntilEventsAreHandled();

        assertThat(savedRows(findStaff(owner).ref())).isZero();
        assertThat(mails.to(owner)).isEmpty();
    }

    // --- Rules for every type

    @Test
    void anInactiveAccountReceivesNothing_alsoNotLater() throws Exception {
        updateStaff(owner, user -> user.setActive(false));
        ask("Question");
        waitUntilEventsAreHandled();
        updateStaff(owner, user -> user.setActive(true));

        assertThat(bell.list(findStaff(owner))).isEmpty();
        assertThat(savedRows(findStaff(owner).ref())).isZero();
        assertThat(mails.to(owner)).isEmpty();
    }

    @Test
    void aFailedEmailIsNotSentAgainAndChangesNothingElse() throws Exception {
        mails.setBroken(true);
        ask("Question");
        await().until(() -> mails.failures() == 1);
        waitForFailedEvent();
        purchaseEventRetry.retryFailedEvents();
        mails.setBroken(false);
        ask("Another question");
        await().until(() -> mails.to(owner).size() == 1);

        assertThat(staffData(owner, NEW_QUESTION))
                .extracting(data -> data.get("excerpt"))
                .containsExactly("Another question", "Question");
        assertThat(mails.to(owner))
                .singleElement()
                .satisfies(mail -> assertThat(mail.html()).contains("Another question"));
    }

    @Test
    void anOldNotificationKeepsItsContent() throws Exception {
        String title = courseTitle();
        Long question = ask("Question");
        waitUntilEventsAreHandled();

        updateCourse(course -> course.setTitle("Renamed " + course.getId()));
        transaction.executeWithoutResult(
                _ -> entityManager.remove(entityManager.find(QuestionLecture.class, question)));

        assertThat(staffData(owner, NEW_QUESTION))
                .singleElement()
                .satisfies(data -> assertThat(data)
                        .containsEntry("course_title", title)
                        .containsEntry("question_title", TITLE)
                        .containsEntry("excerpt", "Question"));
    }

    @Test
    void contentThatWasDeletedBeforeIsSkipped() {
        publish(new QuestionCreatedEvent(UNKNOWN_ID));
        publish(new CourseReviewedEvent(UUID.randomUUID(), UNKNOWN_ID, CourseReviewResult.APPROVED, adminId));
        waitUntilEventsAreHandled();
    }

    @Test
    void theSameEventTwiceAtOnceNotifiesOnce() {
        QuestionCreatedEvent asked = new QuestionCreatedEvent(saveQuestion());
        PaymentReviewStartedEvent review =
                new PaymentReviewStartedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), PRICE);
        transaction.executeWithoutResult(_ -> {
            for (int i = 0; i < 5; i++) {
                eventPublisher.publishEvent(asked);
                eventPublisher.publishEvent(review);
            }
        });
        waitUntilEventsAreHandled();
        publish(asked);
        waitUntilEventsAreHandled();

        assertThat(savedRows(findStaff(owner).ref())).isEqualTo(1);
        assertThat(mails.to(owner)).hasSize(1);
        assertThat(savedRows(admin().ref())).isEqualTo(1);
        assertThat(mails.to(admin().getEmail())).hasSize(1);
    }

    @Test
    void aStaffUserWithNotificationsCanBeDeleted() throws Exception {
        updateStaff(otherInstructor, user -> user.setRole(ERole.ROLE_ADMIN));
        AccountRef account = findStaff(otherInstructor).ref();
        publish(new RefundRequiredEvent(UUID.randomUUID(), UUID.randomUUID(), PRICE));
        waitUntilEventsAreHandled();
        assertThat(savedRows(account)).isEqualTo(1);

        mockMvc.perform(delete("/api/v1/admin/users/{id}", account.id()).with(asStaff(admin().getEmail())))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(savedRows(account)).isZero();
    }

    /** A longer event would make the action that publishes it fail. */
    @ParameterizedTest
    @MethodSource("longestEvents")
    void everyEventFitsIntoItsColumn(Object event) {
        assertThat(eventSerializer.serialize(event).toString()).hasSizeLessThanOrEqualTo(MAX_EVENT_LENGTH);
    }

    static List<Object> longestEvents() {
        UUID uuid = UUID.randomUUID();
        long id = Long.MAX_VALUE;
        return List.of(
                new CourseReviewedEvent(uuid, id, CourseReviewResult.TAKEN_DOWN, id),
                new QuestionCreatedEvent(id),
                new RefundRequiredEvent(uuid, uuid, id),
                new PaymentReviewStartedEvent(uuid, uuid, uuid, id),
                new TransactionUnmatchedEvent(id, ETransactionReason.PROCESSING_FAILED, uuid, uuid, id),
                new NotificationSavedEvent(id, false, false));
    }

    private void publish(Object event) {
        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(event));
    }

    private String courseTitle() {
        return entityManager
                .createQuery("select c.title from Course c where c.id = :id", String.class)
                .setParameter("id", courseId)
                .getSingleResult();
    }

    private Map<String, Object> questionData(Long question, String excerpt) {
        return Map.of(
                "course_id",
                courseId.intValue(),
                "course_title",
                courseTitle(),
                "course_slug",
                slug,
                "lecture_id",
                lectureId.intValue(),
                "lecture_title",
                "First lecture",
                "question_id",
                question.intValue(),
                "question_title",
                TITLE,
                "actor_name",
                "Tran Thi B",
                "excerpt",
                excerpt);
    }
}
