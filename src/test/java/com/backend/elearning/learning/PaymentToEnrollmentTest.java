package com.backend.elearning.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.backend.elearning.PostgresTestConfig;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.service.OrderService;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionOperations;

/** Runs the real payment, order and learning modules, from VNPay's notification to the enrollment. */
// Learning only knows order through its event, so Modulith does not start order and payment by itself.
// The WebSocket connection in common needs the access check of discussion.
@ApplicationModuleTest(
        mode = BootstrapMode.ALL_DEPENDENCIES,
        extraIncludes = {"order", "payment", "discussion"})
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
// Every value that application.yml reads from the environment is fixed, so no real service can be reached.
@TestPropertySource(properties = """
        spring.datasource.username=test
        spring.datasource.password=test
        spring.jpa.hibernate.ddl-auto=create-drop
        spring.cache.type=none
        spring.data.redis.host=localhost
        spring.data.redis.port=1
        spring.mail.host=localhost
        spring.mail.username=test
        spring.mail.password=test
        media.s3.region=ap-southeast-1
        media.s3.bucket=test-bucket
        media.s3.public-base-url=https://cdn.example.com
        media.cloudfront.key-pair-id=placeholder
        media.cloudfront.private-key=placeholder
        oauth2.google.client-id=test
        oauth2.google.client-secret=test
        oauth2.github.client-id=test
        oauth2.github.client-secret=test
        jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=
        mfa.encryption-key=dGVzdC1rZXktdGVzdC1rZXktdGVzdC1rZXktdGVzdC0=
        payment.vnPay.tmnCode=TESTTMN
        payment.vnPay.secretKey=test-secret
        payment.sePay.apiKey=test-sepay-key
        payment.sePay.bank=TPBank
        payment.sePay.accountNumber=0123499999
        payment.sePay.accountName=NGUYEN VAN A
        """)
class PaymentToEnrollmentTest {

    private static final String PAID = "00";
    private static final String CANCELLED = "24";

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private LearningCourseService learningCourseService;

    @Autowired
    private EventPublicationRegistry eventPublications;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionOperations transaction;

    private String email;
    private Long studentId;
    private Long javaCourseId;
    private Long springCourseId;
    private UUID orderId;

    @BeforeEach
    void placeOrder() {
        String id = UUID.randomUUID().toString();
        email = id + "@example.com";
        transaction.executeWithoutResult(_ -> {
            Student student =
                    Student.builder().email(email).password("password").build();
            entityManager.persist(student);
            studentId = student.getId();
            User instructor =
                    User.builder().email(id).role(ERole.ROLE_INSTRUCTOR).build();
            entityManager.persist(instructor);
            javaCourseId = saveCourse("Java " + id, 200_000L, instructor);
            springCourseId = saveCourse("Spring " + id, 300_000L, instructor);
        });
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(email, null, "ROLE_STUDENT"));
        orderId = orderService.createOrder(new OrderPostDto(
                null, List.of(new OrderDetailPostDto(javaCourseId), new OrderDetailPostDto(springCourseId))));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void enrollsStudentInEveryCourse_whenPaymentSucceeds(Scenario scenario) {
        scenario.stimulate(() -> notifyPayment(PAID))
                .andWaitForStateChange(() -> isEnrolled(springCourseId))
                .andExpect(OrderCompletedEvent.class)
                .matching(event -> event.orderId().equals(orderId))
                .toArriveAndVerify((event, confirmation) -> {
                    assertThat(confirmation).isEqualTo(PaymentConfirmation.COMPLETED);
                    assertThat(event.studentId()).isEqualTo(studentId);
                    assertThat(event.courseIds()).containsExactlyInAnyOrder(javaCourseId, springCourseId);
                });

        assertThat(orderStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(isEnrolled(javaCourseId)).isTrue();
    }

    @Test
    void enrollsTheStudentWhoOrdered_whenTheirEmailChangesBeforePayment() {
        String oldEmail = email;
        email = "n" + oldEmail;
        transaction.executeWithoutResult(_ -> {
            entityManager
                    .createQuery("update Student s set s.email = :newEmail where s.email = :oldEmail")
                    .setParameter("newEmail", email)
                    .setParameter("oldEmail", oldEmail)
                    .executeUpdate();
            entityManager.persist(
                    Student.builder().email(oldEmail).password("password").build());
        });

        notifyPayment(PAID);
        await().until(() -> learningCourseService.countStudentByCourseId(javaCourseId) == 1);

        assertThat(isEnrolled(javaCourseId)).isTrue();
        assertThat(isEnrolled(springCourseId)).isTrue();
        assertThat(learningCourseService.existsByStudentAndCourse(oldEmail, javaCourseId))
                .isFalse();
    }

    @Test
    void failsOrderWithoutEnrolling_whenPaymentFails(Scenario scenario) {
        scenario.stimulate(() -> notifyPayment(CANCELLED))
                .andWaitForStateChange(this::orderStatus, EOrderStatus.FAILURE::equals)
                .andVerifyEvents(events ->
                        assertThat(events.ofType(OrderCompletedEvent.class)).isEmpty());

        assertThat(isEnrolled(javaCourseId)).isFalse();
        assertThat(isEnrolled(springCourseId)).isFalse();
    }

    @Test
    void enrollsStudent_whenPaymentSucceedsAfterAFailedAttempt() {
        notifyPayment(CANCELLED);
        waitUntilEventsAreHandled();
        assertThat(orderStatus()).isEqualTo(EOrderStatus.FAILURE);

        notifyPayment(PAID);
        waitUntilEventsAreHandled();

        assertThat(orderStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(isEnrolled(javaCourseId)).isTrue();
    }

    @Test
    void enrollsStudentOnce_whenVnPayRepeatsTheNotification() {
        notifyPayment(PAID);
        waitUntilEventsAreHandled();

        assertThat(notifyPayment(PAID)).isEqualTo(PaymentConfirmation.ALREADY_COMPLETED);
        waitUntilEventsAreHandled();

        assertThat(learningCourseService.countStudentByCourseId(javaCourseId)).isEqualTo(1);
    }

    @Test
    void enrollsStudentOnce_whenTheOrderEventIsDeliveredAgain(Scenario scenario) {
        notifyPayment(PAID);
        waitUntilEventsAreHandled();

        scenario.publish(new OrderCompletedEvent(orderId, studentId, List.of(javaCourseId, springCourseId)))
                .andWaitForStateChange(this::allEventsHandled);

        assertThat(learningCourseService.countStudentByCourseId(javaCourseId)).isEqualTo(1);
        assertThat(learningCourseService.countStudentByCourseId(springCourseId)).isEqualTo(1);
    }

    @Test
    void keepsOrderCompleted_whenAFailureEventArrivesLate(Scenario scenario) {
        notifyPayment(PAID);
        waitUntilEventsAreHandled();

        scenario.publish(new PaymentFailedEvent(orderId)).andWaitForStateChange(this::allEventsHandled);

        assertThat(orderStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(isEnrolled(javaCourseId)).isTrue();
    }

    private Long saveCourse(String title, long price, User instructor) {
        Course course = Course.builder()
                .status(CourseStatus.PUBLISHED)
                .title(title)
                .price(price)
                .user(instructor)
                .build();
        entityManager.persist(course);
        return course.getId();
    }

    private boolean isEnrolled(Long courseId) {
        return learningCourseService.existsByStudentAndCourse(email, courseId);
    }

    private EOrderStatus orderStatus() {
        return entityManager
                .createQuery("select o.status from Order o where o.id = :id", EOrderStatus.class)
                .setParameter("id", orderId)
                .getSingleResult();
    }

    /** Events are stored in the same transaction as the change, so none can be missed here. */
    private boolean allEventsHandled() {
        return eventPublications.findIncompletePublications().isEmpty();
    }

    private void waitUntilEventsAreHandled() {
        await().until(this::allEventsHandled);
    }

    private PaymentConfirmation notifyPayment(String resultCode) {
        String txnRef = entityManager
                .createQuery("select p.txnRef from Payment p where p.orderId = :id", String.class)
                .setParameter("id", orderId)
                .getSingleResult();
        Map<String, String> params = new TreeMap<>(Map.of(
                "vnp_TmnCode",
                "TESTTMN",
                "vnp_TxnRef",
                txnRef,
                "vnp_Amount",
                "50000000",
                "vnp_PayDate",
                "20261223101500",
                "vnp_ResponseCode",
                resultCode,
                "vnp_TransactionStatus",
                resultCode));
        params.put("vnp_SecureHash", sign(params));
        return paymentService.confirmPayment(params);
    }

    private static String sign(Map<String, String> sortedParams) {
        String data = sortedParams.entrySet().stream()
                .map(param -> param.getKey() + "=" + param.getValue())
                .collect(Collectors.joining("&"));
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
