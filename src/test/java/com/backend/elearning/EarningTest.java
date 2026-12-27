package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

/** The share of an instructor is recorded when an order succeeds (spec 013, part B). */
class EarningTest extends PayoutApiTest {

    private static final String SUSPECTED = "07";

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    @AfterEach
    void cleanUp() {
        allowEarnings();
        jdbcTemplate.execute("delete from event_publication");
    }

    @Test
    void theExampleOfTheSpec() throws Exception {
        String instructor = owner;
        Long first = priced(126_000);
        Long second = newCourseOf(instructor, 270_000);

        pay(placeOrder(null, first, second), PAID);

        assertThat(amountsOf(instructor)).containsExactlyInAnyOrder(63_000L, 135_000L);
        assertThat(earningsOf(instructor))
                .allSatisfy(earning -> assertThat(earning)
                        .containsEntry("percent", 50)
                        .containsEntry("payout_id", null)
                        .hasEntrySatisfying(
                                "earned_at", time -> assertThat(time).hasToString("2027-01-10 12:00:00.0")));
        assertThat(earningsOf(instructor))
                .extracting(earning -> earning.get("final_price"))
                .containsExactlyInAnyOrder(126_000L, 270_000L);
    }

    @Test
    void theAmountIsRoundedDown() throws Exception {
        pay(placeOrder(null, priced(99_999)), PAID);

        assertThat(amountsOf(owner)).containsExactly(49_999L);
    }

    @Test
    void theShareIsTakenFromTheDiscountedPrice() throws Exception {
        createCoupon(code, 10, null);

        pay(placeOrder(code, courseId), PAID);

        assertThat(amountsOf(owner)).containsExactly(90_000L);
    }

    @Test
    void aNewShareOnlyAppliesToLaterOrders() throws Exception {
        String instructor = owner;
        pay(placeOrder(null, courseId), PAID);
        Long second = newCourseOf(instructor, 200_000);

        changeShare(30).andExpect(jsonPath("$.status").value("200"));
        pay(placeOrder(null, second), PAID);

        assertThat(amountsOf(instructor)).containsExactly(100_000L, 60_000L);
        assertThat(earningsOf(instructor))
                .extracting(earning -> earning.get("percent"))
                .containsExactly(50, 30);
    }

    @Test
    void aShareOf0RecordsNothing() throws Exception {
        changeShare(0).andExpect(jsonPath("$.status").value("200"));

        pay(placeOrder(null, courseId), PAID);

        assertThat(earningsOf(owner)).isEmpty();
    }

    @Test
    void aCourseTheStudentAlreadyHasCreatesNoEarning() throws Exception {
        String instructor = owner;
        Long owned = courseId;
        Long isNew = newCourseOf(instructor, 300_000);
        UUID order = placeOrder(null, owned, isNew);
        courseId = owned;
        transaction.executeWithoutResult(_ -> enroll(student));

        pay(order, PAID);

        assertThat(payment(order).getRefundAmount()).isEqualTo(200_000);
        assertThat(amountsOf(instructor)).containsExactly(150_000L);
    }

    @Test
    void onlySuccessfulOrdersCreateEarnings() throws Exception {
        UUID order = placeOrder(null, courseId);
        assertThat(earningsOf(owner)).isEmpty();
        pay(order, "24");
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(earningsOf(owner)).isEmpty();

        UUID suspected = placeOrder(null, courseId);
        pay(suspected, SUSPECTED);
        assertThat(earningsOf(owner)).isEmpty();

        // A month later, so the earning belongs to the month of the decision.
        setTime(LocalDateTime.of(2027, 2, 1, 0, 30));
        send(put("/api/v1/admin/payments/{id}/review", payment(suspected).getId()), "{\"decision\": \"ACCEPT\"}", admin)
                .andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();

        assertThat(amountsOf(owner)).containsExactly(100_000L);
        assertThat(earningsOf(owner).getFirst().get("earned_at")).hasToString("2027-02-01 00:30:00.0");
    }

    @Test
    void ordersOf0AndFreeCoursesCreateNoEarning() throws Exception {
        createCoupon(code, 100, null);
        placeOrder(code, courseId);
        waitUntilEventsAreHandled();
        assertThat(earningsOf(owner)).isEmpty();

        createCourse();
        updateCourse(course -> {
            course.setFree(true);
            course.setPrice(0L);
        });
        placeOrder(null, courseId);
        waitUntilEventsAreHandled();

        assertThat(count("instructor_earning")).isZero();
    }

    @Test
    void aCourseOfAnAdminCreatesNoEarning() throws Exception {
        updateCourse(course -> course.getUser().setRole(ERole.ROLE_ADMIN));

        pay(placeOrder(null, courseId), PAID);

        assertThat(count("instructor_earning")).isZero();
    }

    @RepeatedTest(3)
    void aRepeatedEventCreatesOneEarning() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentCompletedEvent event = new PaymentCompletedEvent(order, 200_000);

        transaction.executeWithoutResult(_ -> {
            eventPublisher.publishEvent(event);
            eventPublisher.publishEvent(event);
        });
        waitUntilEventsAreHandled();
        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(event));
        waitUntilEventsAreHandled();

        assertThat(amountsOf(owner)).containsExactly(100_000L);
    }

    @Test
    void theOrderWaitsUntilItsEarningIsRecorded() throws Exception {
        UUID order = placeOrder(null, courseId);
        jdbcTemplate.execute("alter table instructor_earning add constraint blocked check (amount < 0)");

        notifyPayment(order, PAID);
        await().until(() -> jdbcTemplate.queryForObject(
                        "select count(*) from event_publication where status = 'FAILED'", Integer.class)
                == 1);
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(enrollments(student, courseId)).isZero();

        allowEarnings();
        purchaseEventRetry.retryFailedEvents();
        waitUntilEventsAreHandled();

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
        assertThat(amountsOf(owner)).containsExactly(100_000L);
    }

    @Test
    void laterChangesDoNotAffectAnEarning() throws Exception {
        pay(placeOrder(null, courseId), PAID);
        List<Map<String, Object>> before = earningsOf(owner);

        updateCourse(course -> {
            course.setPrice(500_000L);
            course.setStatus(CourseStatus.UNPUBLISHED);
            User instructor = course.getUser();
            instructor.setActive(false);
        });

        assertThat(before).hasSize(1);
        assertThat(earningsOf(owner)).isEqualTo(before);
    }

    @RepeatedTest(3)
    void aShareChangedDuringTheSaleIsEitherTheOldOrTheNewOne() throws Exception {
        UUID order = placeOrder(null, courseId);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> change = executor.submit(
                    () -> changeShare(30).andExpect(jsonPath("$.status").value("200")));
            notifyPayment(order, PAID);
            change.get();
        }
        waitUntilEventsAreHandled();

        Map<String, Object> earning = earningsOf(owner).getFirst();
        int percent = (int) earning.get("percent");
        assertThat(percent).isIn(30, 50);
        assertThat(earning).containsEntry("amount", 200_000L * percent / 100);
    }

    private Long priced(long price) {
        updateCourse(course -> course.setPrice(price));
        return courseId;
    }

    private Long newCourseOf(String instructor, long price) {
        String buyer = student;
        Long course = newCourse(price);
        updateCourse(saved -> saved.setUser(entityManager.find(User.class, idOf(instructor))));
        student = buyer;
        return course;
    }

    private List<Long> amountsOf(String instructor) {
        return earningsOf(instructor).stream()
                .map(earning -> (Long) earning.get("amount"))
                .toList();
    }

    private void allowEarnings() {
        jdbcTemplate.execute("alter table instructor_earning drop constraint if exists blocked");
    }
}
