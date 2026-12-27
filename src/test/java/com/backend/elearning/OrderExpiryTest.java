package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.internal.OrderExpiry;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.model.EPaymentStatus;
import java.time.LocalDateTime;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** What happens to an order that is not paid within 15 minutes. */
class OrderExpiryTest extends PurchaseApiTest {

    private static final LocalDateTime EXPIRY = NOW.plusMinutes(15);

    @Autowired
    private OrderExpiry orderExpiry;

    @Test
    void expiredOrderGetsNoPaymentLinkBeforeAndAfterTheJob() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(EXPIRY);

        expectError(requestPaymentLink(order), "400", ErrorCode.ORDER_EXPIRED);
        orderExpiry.closeExpiredOrders();
        expectError(requestPaymentLink(order), "400", ErrorCode.ORDER_EXPIRED);

        assertExpired(order);
    }

    @Test
    void orderCanBePaidUntilJustBeforeItExpires() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(EXPIRY.minusNanos(1000));

        orderExpiry.closeExpiredOrders();

        requestPaymentLink(order).andExpect(jsonPath("$.status").value("200"));
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "Asia/Ho_Chi_Minh"})
    void linkExpiresWithTheOrder_inVietnamTime(String serverZone) throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));
            UUID order = placeOrder(null, courseId);
            setTime(NOW.plusMinutes(10));

            assertThat(body(requestPaymentLink(order)))
                    .contains("vnp_CreateDate=20270110121000&")
                    .contains("vnp_ExpireDate=20270110121500&");
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void priceIsKeptUntilTheOrderExpires() throws Exception {
        createCoupon(code, 10, null);
        sendJson(put(COUPONS + "/{id}", couponId()), couponJson(code, 10, null, NOW.minusDays(1), NOW.plusMinutes(1)));
        UUID order = placeOrder(code, courseId);
        setTime(NOW.plusMinutes(14));

        assertThat(body(requestPaymentLink(order))).contains("vnp_Amount=18000000&");
    }

    @Test
    void expiredOrderReleasesTheCoupon() throws Exception {
        createCoupon(code, 10, 1);
        placeOrderAs(enrolledStudentOfAnotherCourse(), code, courseId);
        expectError(sendOrder(code, courseId), "400", ErrorCode.COUPON_USED_UP);

        setTime(EXPIRY);
        orderExpiry.closeExpiredOrders();

        placeOrder(code, courseId);
    }

    @Test
    void moneyThatArrivesAfterTheExpiryStillBuysTheCourse() throws Exception {
        createCoupon(code, 10, 1);
        UUID order = placeOrder(code, courseId);
        setTime(EXPIRY.plusMinutes(5));
        orderExpiry.closeExpiredOrders();
        assertExpired(order);

        pay(order, PAID);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(order).getReasonFailed()).isNull();
        assertThat(payment(order).getAmount()).isEqualTo(180_000L);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
        expectError(requestPaymentLink(order), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
    }

    @RepeatedTest(5)
    void moneyThatArrivesDuringTheExpiryBuysTheCourse() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(EXPIRY);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> expiry = executor.submit(orderExpiry::closeExpiredOrders);
            Future<String> payment = executor.submit(() -> notifyPayment(order, PAID));
            expiry.get();
            assertThat(payment.get()).contains("\"00\"");
        }
        waitUntilEventsAreHandled();

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    @Test
    void orderThatAnAdminCompletedByHandKeepsItsStatus() throws Exception {
        UUID order = placeOrder(null, courseId);
        // Admins could do this before spec 012.
        transaction.executeWithoutResult(_ -> order(order).setStatus(EOrderStatus.SUCCESS));
        setTime(EXPIRY);

        orderExpiry.closeExpiredOrders();

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.FAILED);
    }

    private void assertExpired(UUID order) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(order).getReasonFailed()).isEqualTo("Expired");
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.FAILED);
    }

    private Long couponId() {
        return entityManager
                .createQuery("select c.id from Coupon c where c.code = :code", Long.class)
                .setParameter("code", code)
                .getSingleResult();
    }

    private String enrolledStudentOfAnotherCourse() {
        String buyer = enrolledStudent;
        createCourse();
        return buyer;
    }
}
