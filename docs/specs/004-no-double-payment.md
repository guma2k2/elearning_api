# 004: A student does not pay twice for one course

**Status:** Approved on 2026-12-25. Implemented (all three steps).
**Modules:** `order`, `payment`, `learning`

## Context

Since spec 003, a course the student is already enrolled in is refused in the cart and in new orders. A student can still pay twice, because enrollment only happens after payment:

1. **Two unpaid orders.** The student orders a course, leaves the VNPay page and checks out again. Both orders can be paid.
2. **The same course twice in one order.** `POST /orders` with a repeated `course_id` charges for it twice.
3. **An old VNPay page.** It stays payable for up to 15 minutes, whatever happens to the order in the meantime.

After a second payment, the student is not enrolled again, but nobody is told that they paid too much.

The website creates a new order at every checkout. It has no way to continue paying an old order.

## Decisions

- A new order replaces the student's older unpaid orders for the same course.
- Money that arrives anyway is flagged, and an admin refunds it by hand.
- If a payment covers both owned and new courses, the student gets the new ones and the rest is refunded.
- The rule is enforced in code. No unique constraint and no purchase table are added.

## Terms

- **Unpaid order:** an order with status `PENDING`.
- **Owned course:** the student is enrolled in it, or has already paid for it in another order. The second part matters because enrollment is saved shortly after the payment.
- **Extra payment:** the part of a payment that covers courses the student already owned when it arrived.

## Do

- Cancel older unpaid orders for the same course when a new order is created.
- Refuse an order that lists the same course twice.
- Decide what is owned when a payment arrives, and record the extra payment.
- Let admins list the payments that need a refund and mark them as refunded.
- Handle one student's orders and payments one at a time, so that two requests at once cannot both pass the check. Different students must not wait for each other.

## Don't

- Don't add unique constraints or a purchase table.
- Don't call VNPay's refund API. The refund itself is made outside this application.
- Don't reject or drop a valid VNPay payment. The money has already been taken, so it must be recorded.
- Don't change the replies to VNPay, the signature check or the amount check.
- Don't change URLs, request formats or successful responses of existing endpoints.
- Don't add order or payment statuses. The database may reject new values in the existing status columns.
- Don't change or refund past orders and payments.
- Don't make `payment` depend on `order`, because `order` already depends on `payment`.
- Don't update `docs/system-design` yet.

## Rules

**Creating an order**

1. A course may appear only once in an order. Otherwise the request returns `bad_request` and nothing is saved.
2. A course the student owns is refused with `course_already_enrolled`, as in spec 003. This now also covers a course that is paid for but not enrolled yet.
3. When an order is created, the student's unpaid orders that share at least one course with it are cancelled: status `FAILURE`, with a reason that names the new order. Their pending payments become `FAILED`.
4. A cancelled order is cancelled completely, including its other courses. Those courses are not put back in the cart.
5. Unpaid orders without a shared course are not touched.
6. If the new order is refused or fails, no old order is cancelled.

**Starting a payment**

7. A cancelled order cannot get a new VNPay page. The request returns `payment_already_processed`, as it does today for any payment that is not pending.

**When a payment succeeds**

8. The payment is always recorded as `COMPLETED`, and its order becomes `SUCCESS`, even if the order had been cancelled.
9. The student is enrolled in each course of the order that they do not own yet. So the first payment to arrive gets the course, whichever order it belongs to.
10. Owned courses in the order are an extra payment. The amount to refund is the amount paid, minus what the order would have cost with only the new courses, using the same prices and coupon.
11. If every course is owned, the whole amount is flagged. If the amount to refund is 0, nothing is flagged.
12. The student's other unpaid orders that contain a course they now own are cancelled as in rule 3.
13. When VNPay reports the same payment again, nothing changes: no second enrollment and no second refund flag.
14. A failed payment works as today and never flags a refund.

**Refunds**

15. The amount to refund, and when it was marked as refunded, are stored with the payment. This needs new nullable columns, but no constraint.
16. Admins can list the payments waiting for a refund, oldest first, with pages. Each entry shows the payment id, order id, student email, amount paid, amount to refund, payment date and the bank transaction number.
17. Admins can mark a payment as refunded. Doing it again changes nothing and returns success.
18. Marking a payment that has nothing to refund returns `payment_not_refundable`. An unknown payment returns `payment_not_found`.
19. Only admins can use these endpoints. Others get `unauthorized`, and callers who are not logged in get `unauthenticated`.

New endpoints:

- `GET /api/v1/admin/payments/refunds`
- `PUT /api/v1/admin/payments/{paymentId}/refunded`

## Done when

**Orders**

- [ ] A second order for the same course is created, and the first becomes `FAILURE` with a reason. Its payment becomes `FAILED`.
- [ ] Asking for a VNPay page for the cancelled order returns `payment_already_processed`.
- [ ] An old order with courses A and B is cancelled by a new order for A. An unpaid order for C is unchanged.
- [ ] Another student's unpaid order for the same course is unchanged.
- [ ] An order listing one course twice returns `bad_request`. No order or payment is saved, and the cart is unchanged.
- [ ] An order for an owned course, or with a wrong coupon, is refused and cancels nothing.
- [ ] An order for a course that is paid but not enrolled yet returns `course_already_enrolled`.

**Payments**

- [ ] A normal purchase works as before: order `SUCCESS`, one enrollment, nothing to refund.
- [ ] Paying a cancelled order for a course the student does not own enrolls them, and cancels their newer unpaid order for it.
- [ ] Paying a second order for an owned course adds no enrollment and flags the full amount.
- [ ] Paying an order with one owned and one new course enrolls the student in the new one, and flags only the owned one's share.
- [ ] The same case with a coupon: the amount to refund plus the cost of the new course equals the amount paid.
- [ ] VNPay reporting the same payment twice flags one refund, with the same amount.
- [ ] A failed payment flags nothing.

**Refunds**

- [ ] An admin sees a flagged payment in the list. After it is marked as refunded, it is gone from the list.
- [ ] Marking it again returns success and keeps the first refund date.
- [ ] A payment with nothing to refund returns `payment_not_refundable`, and an unknown id returns `payment_not_found`.
- [ ] Students and instructors get `unauthorized`. Anonymous callers get `unauthenticated`.

**Concurrency** (tested on PostgreSQL)

- [ ] Two orders for the same course sent at once by one student: only one stays unpaid, the other is cancelled.
- [ ] Two payments for the same course confirmed at once: one enrollment, and exactly one payment is flagged.
- [ ] A payment that arrives while the student creates a new order for that course ends in one of two ways: the new order is refused, or it is created and then cancelled. It never stays payable.
- [ ] VNPay's report and the student's return to the website arriving at once still count as one payment.
- [ ] None of these cases returns `internal_error`.

## Impact on existing work

- **Database:** new nullable columns on `payment`. Existing rows need no change.
- **Website:** checkout works without changes. The orders page shows more orders with status `FAILURE`. Admins need a refund page, or have to call the endpoints directly until there is one.
- **Admins:** someone must check the refund list regularly, because no message is sent.

## Open questions

Each has a suggestion, which is already used in the rules above.

1. **A cancelled order is paid late, and the student does not own the course yet.** Suggestion: give them the course (rule 9). Refunding would leave them without the course they just paid for.
2. **An old order also contains other courses.** Suggestion: cancel all of it, and don't refill the cart (rule 4). Removing only the shared course would change the price of an order that may be on the VNPay page.
3. **The same course twice in one order.** Suggestion: refuse it (rule 1) instead of silently removing the repeat, because it points to a mistake in the caller.
4. **Should the student be told about a refund?** Suggestion: not in this spec. The admin contacts them.
5. **Should revenue statistics subtract refunds?** Suggestion: not in this spec. They keep counting the full amount paid.

## Known risks, not covered

- **Code only:** without a database constraint, any later code, script or manual SQL that skips the check can still create duplicates. A unique constraint on `learning_course (student_id, course_id)` can be added later as a second safety net, after existing duplicates are removed.
- **Payments already made twice** before this change are not found or flagged.
- **An interrupted step after a payment:** enrollment runs after the payment is saved. If it fails, the payment is recorded but the student has no course. The plan should check what happens to it today.
- **Orders that are never paid** and never replaced stay `PENDING` forever, as today.
