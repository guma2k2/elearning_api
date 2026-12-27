package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.modulith.events.core.Staleness;

/** Checks that a paid order still leads to an enrollment when the step after the payment fails. */
class PurchaseRetryTest extends CourseApiTest {

    private static final long PRICE = 200_000L;
    private static final int MAX_ATTEMPTS = 10;

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private EventPublicationRegistry eventPublications;

    @Autowired
    private Staleness staleness;

    @Autowired
    private FakeMailSender mails;

    private UUID orderId;
    private Long studentId;

    @BeforeEach
    void saveOrder() {
        execute("delete from event_publication");
        transaction.executeWithoutResult(_ -> {
            Order order = Order.builder()
                    .student(findStudent(otherStudent))
                    .status(EOrderStatus.PENDING)
                    .build();
            entityManager.persist(order);
            entityManager.persist(OrderDetail.builder()
                    .order(order)
                    .course(entityManager.getReference(Course.class, courseId))
                    .price(PRICE)
                    .finalPrice(PRICE)
                    .build());
            entityManager.persist(Payment.builder()
                    .orderId(order.getId())
                    .studentId(order.getStudent().getId())
                    .amount(PRICE)
                    .status(EPaymentStatus.COMPLETED)
                    .txnRef(UUID.randomUUID().toString())
                    .build());
            orderId = order.getId();
            studentId = order.getStudent().getId();
        });
    }

    @AfterEach
    void removeEvents() {
        allowEnrollments();
        mails.setBroken(false);
        execute("delete from event_publication");
    }

    @Test
    void failedEnrollmentIsCompletedByTheRetry() {
        blockEnrollments();
        publish(new PaymentCompletedEvent(orderId, PRICE));
        awaitStatus("OrderCompletedEvent", "FAILED");
        assertThat(enrollments()).isZero();

        allowEnrollments();
        purchaseEventRetry.retryFailedEvents();
        awaitStatus("OrderCompletedEvent", "COMPLETED");

        assertThat(enrollments()).isEqualTo(1);
        assertThat(refundAmount()).isNull();
    }

    @Test
    void interruptedEventIsPickedUp() {
        blockEnrollments();
        publish(new PaymentCompletedEvent(orderId, PRICE));
        awaitStatus("OrderCompletedEvent", "FAILED");
        allowEnrollments();
        // What the table looks like when the app stopped while the event was being handled.
        execute("update event_publication set status = 'PROCESSING',"
                + " publication_date = now() - interval '6 minutes',"
                + " last_resubmission_date = now() - interval '6 minutes'"
                + " where status = 'FAILED'");

        eventPublications.markStalePublicationsFailed(staleness);
        purchaseEventRetry.retryFailedEvents();
        awaitStatus("OrderCompletedEvent", "COMPLETED");

        assertThat(enrollments()).isEqualTo(1);
    }

    @Test
    void recentUnfinishedEventIsLeftAlone() {
        blockEnrollments();
        publish(new PaymentCompletedEvent(orderId, PRICE));
        awaitStatus("OrderCompletedEvent", "FAILED");
        execute("update event_publication set status = 'PROCESSING' where status = 'FAILED'");

        eventPublications.markStalePublicationsFailed(staleness);
        purchaseEventRetry.retryFailedEvents();

        assertThat(status("OrderCompletedEvent")).isEqualTo("PROCESSING");
    }

    @Test
    void samePaymentEventTwiceAtOnceRefundsNothing() {
        PaymentCompletedEvent event = new PaymentCompletedEvent(orderId, PRICE);
        transaction.executeWithoutResult(_ -> {
            eventPublisher.publishEvent(event);
            eventPublisher.publishEvent(event);
        });
        await().until(() -> eventPublications.findIncompletePublications().isEmpty());

        assertThat(enrollments()).isEqualTo(1);
        assertThat(refundAmount()).isNull();
    }

    @Test
    void failedEmailEventIsNotRetried() {
        // Its listener creates a new password, so a retry would replace the one the student uses.
        mails.setBroken(true);
        publish(new SocialStudentRegisteredEvent(studentId, OauthProvider.GOOGLE));
        awaitStatus("SocialStudentRegisteredEvent", "FAILED");
        String password = findStudent(otherStudent).getPassword();

        purchaseEventRetry.retryFailedEvents();

        assertThat(status("SocialStudentRegisteredEvent")).isEqualTo("FAILED");
        assertThat(attempts("SocialStudentRegisteredEvent")).isEqualTo(1);
        assertThat(findStudent(otherStudent).getPassword()).isEqualTo(password);
    }

    @Test
    void eventThatAlwaysFailsIsGivenUp() {
        publish(new OrderCompletedEvent(orderId, UNKNOWN_ID, List.of(courseId)));
        awaitStatus("OrderCompletedEvent", "FAILED");

        for (int retry = 1; retry < MAX_ATTEMPTS; retry++) {
            int attemptsBefore = attempts("OrderCompletedEvent");
            purchaseEventRetry.retryFailedEvents();
            await().until(() -> attempts("OrderCompletedEvent") > attemptsBefore
                    && status("OrderCompletedEvent").equals("FAILED"));
        }
        purchaseEventRetry.retryFailedEvents();

        assertThat(status("OrderCompletedEvent")).isEqualTo("ABANDONED");
        assertThat(attempts("OrderCompletedEvent")).isEqualTo(MAX_ATTEMPTS);
    }

    private void publish(Object event) {
        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(event));
    }

    /** Lets reads work, but makes every new enrollment fail in the database. */
    private void blockEnrollments() {
        execute("alter table learning_course add constraint blocked check (false) not valid");
    }

    private void allowEnrollments() {
        execute("alter table learning_course drop constraint if exists blocked");
    }

    private void execute(String sql) {
        transaction.executeWithoutResult(
                _ -> entityManager.createNativeQuery(sql).executeUpdate());
    }

    private void awaitStatus(String eventType, String expected) {
        await().until(() -> expected.equals(status(eventType)));
    }

    private String status(String eventType) {
        return (String) latest("status", eventType);
    }

    private int attempts(String eventType) {
        return ((Number) latest("completion_attempts", eventType)).intValue();
    }

    /** Leaves out the notification about a purchase, which has its own listener for the same event. */
    private Object latest(String column, String eventType) {
        return entityManager
                .createNativeQuery("select " + column + " from event_publication where event_type like :type"
                        + " and listener_id not like '%OrderNotificationListener%'"
                        + " order by publication_date desc limit 1")
                .setParameter("type", "%." + eventType)
                .getResultList()
                .stream()
                .findFirst()
                .orElse("");
    }

    private long enrollments() {
        return entityManager
                .createQuery("select count(lc) from LearningCourse lc where lc.student.id = :id", Long.class)
                .setParameter("id", studentId)
                .getSingleResult();
    }

    private Long refundAmount() {
        return entityManager
                .createQuery("select p from Payment p where p.orderId = :id", Payment.class)
                .setParameter("id", orderId)
                .getSingleResult()
                .getRefundAmount();
    }
}
