package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.payment.model.PaymentTransaction;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Admins are told about each new item of their three payment lists (spec 015, rules 15 and 16). */
class PaymentNotificationTest extends NotificationApiTest {

    private static final String REVIEW = "REVIEW";
    private static final String TRANSACTION = "TRANSACTION";
    private static final long WRONG_AMOUNT = 150_000L;

    @Test
    void moneyWithoutAnOrderIsToldToEveryActiveAdmin() throws Exception {
        updateStaff(otherInstructor, user -> user.setRole(ERole.ROLE_ADMIN));
        updateStaff(owner, user -> {
            user.setRole(ERole.ROLE_ADMIN);
            user.setActive(false);
        });

        PaymentTransaction transfer = receive("no code from NGUYEN VAN B", PRICE);

        for (String email : List.of(admin().getEmail(), otherInstructor)) {
            assertThat(staffData(email, PAYMENT))
                    .singleElement()
                    .satisfies(data -> assertThat(data)
                            .containsEntry("kind", TRANSACTION)
                            .containsEntry("transaction_id", transfer.getId().intValue())
                            .containsEntry("payment_id", null)
                            .containsEntry("order_id", null)
                            .containsEntry("amount", (int) PRICE));
            assertThat(mails.to(email))
                    .singleElement()
                    .satisfies(mail -> assertThat(mail.html()).doesNotContain("NGUYEN VAN B", "0123499999"));
        }
        assertThat(savedRows(findStaff(owner).ref())).isZero();
        assertThat(mails.to(owner)).isEmpty();
    }

    /** More than there are database connections. */
    @Test
    void manyAdminsAreToldAtOnce() throws Exception {
        List<String> emails =
                IntStream.range(0, 30).mapToObj(i -> "many-" + i + "-" + code).toList();
        transaction.executeWithoutResult(_ -> emails.forEach(email -> entityManager.persist(
                User.builder().email(email).active(true).role(ERole.ROLE_ADMIN).build())));

        receive("no code", PRICE);

        assertThat(emails).allSatisfy(email -> {
            assertThat(savedRows(findStaff(email).ref())).isEqualTo(1);
            assertThat(mails.to(email)).hasSize(1);
        });
        transaction.executeWithoutResult(
                _ -> emails.forEach(email -> findStaff(email).setActive(false)));
    }

    @Test
    void moneyForAPaidOrderIsTold() throws Exception {
        UUID order = placeOrder(null, courseId);
        String paymentCode = codeOf(order);
        receive(paymentCode, PRICE);
        assertThat(paymentData()).isEmpty();

        PaymentTransaction second = receive(paymentCode, WRONG_AMOUNT);

        assertThat(paymentData()).containsExactly(transactionData(second, order, WRONG_AMOUNT));
    }

    @Test
    void aPaymentThroughBothGatewaysIsToldOnce() throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), PRICE);

        pay(order, PAID);
        pay(order, PAID);

        assertThat(paymentData())
                .singleElement()
                .satisfies(data -> assertThat(data)
                        .containsEntry("kind", TRANSACTION)
                        .containsEntry("order_id", order.toString())
                        .containsEntry("amount", (int) PRICE));
    }

    @Test
    void eachWrongTransferOfAPaidOrderIsTold() throws Exception {
        UUID order = placeOrder(null, courseId);
        String paymentCode = codeOf(order);
        PaymentTransaction first = receive(paymentCode, 50_000);
        PaymentTransaction second = receive(paymentCode, WRONG_AMOUNT);
        // The order's own amount, not what was received.
        assertThat(paymentData()).containsExactly(reviewData(order));

        receive(paymentCode, PRICE);

        assertThat(paymentData())
                .containsExactlyInAnyOrder(
                        reviewData(order),
                        transactionData(first, order, 50_000),
                        transactionData(second, order, WRONG_AMOUNT));
        assertThat(waitingTransactions()).hasSize(2);
        assertThat(mails.to(admin().getEmail())).hasSize(3);
    }

    @Test
    void aReviewIsToldAgainOnlyWhenItIsOpenedAgain() throws Exception {
        UUID order = placeOrder(null, courseId);
        String paymentCode = codeOf(order);
        receive(paymentCode, WRONG_AMOUNT);
        review(order, "CLOSE");
        assertThat(paymentData()).containsExactly(reviewData(order));

        receive(paymentCode, WRONG_AMOUNT);

        assertThat(paymentData()).containsExactly(reviewData(order), reviewData(order));
    }

    @Test
    void anAcceptedReviewIsNotTold() throws Exception {
        UUID order = placeOrder(null, courseId);
        receive(codeOf(order), WRONG_AMOUNT);

        review(order, "ACCEPT");

        assertBought(order);
        assertThat(paymentData()).containsExactly(reviewData(order));
    }

    @Test
    void anAssignedTransactionThatComesBackIsToldAgain() throws Exception {
        UUID order = placeOrder(null, courseId);
        String paymentCode = codeOf(order);
        PaymentTransaction transfer = receive("no code", WRONG_AMOUNT);
        assign(transfer.getId(), order);
        waitUntilEventsAreHandled();

        receive(paymentCode, PRICE);

        assertThat(paymentData())
                .filteredOn(data -> TRANSACTION.equals(data.get("kind")))
                .extracting(data -> data.get("transaction_id"), data -> data.get("order_id"))
                .containsExactly(
                        tuple(transfer.getId().intValue(), order.toString()),
                        tuple(transfer.getId().intValue(), null));
    }

    @Test
    void aRefundThatIsRecordedAgainIsToldOnce() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, PAID);

        paymentService.recordRefund(order, 100_000);
        waitUntilEventsAreHandled();
        paymentService.recordRefund(order, 100_000);
        waitUntilEventsAreHandled();

        assertThat(paymentData())
                .singleElement()
                .satisfies(data -> assertThat(data)
                        .containsEntry("kind", "REFUND")
                        .containsEntry("payment_id", payment(order).getId().toString())
                        .containsEntry("transaction_id", null)
                        .containsEntry("amount", 100_000));
    }

    private List<Map<String, Object>> paymentData() {
        return bell.data(admin(), PAYMENT);
    }

    private Map<String, Object> transactionData(PaymentTransaction transfer, UUID order, long amount) {
        return data(TRANSACTION, order, transfer.getId().intValue(), amount);
    }

    private Map<String, Object> reviewData(UUID order) {
        return data(REVIEW, order, null, PRICE);
    }

    private Map<String, Object> data(String kind, UUID order, Integer transactionId, long amount) {
        Map<String, Object> data = new HashMap<>();
        data.put("kind", kind);
        data.put("payment_id", payment(order).getId().toString());
        data.put("order_id", order.toString());
        data.put("transaction_id", transactionId);
        data.put("amount", (int) amount);
        return data;
    }
}
