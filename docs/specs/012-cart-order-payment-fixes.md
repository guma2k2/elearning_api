# 012: Cart, order and payment edge cases, and SePay

**Status:** Approved on 2026-12-27, including part H (SePay). The choices are listed under "Settled questions" and "Part H: Settled questions". Checked against the code later that day, which added the answers 6 to 9 and changed rules 7, 18 and 69.
**Modules:** `order`, `payment`, `learning`, `course`
**Related:** "Rule 004-8" means rule 8 of `docs/specs/004-no-double-payment.md`. Part B needs the `payment.expires_at` column of spec 011, so implement part A of spec 011 first.

The spec has 8 parts. **Do part G first,** because it changes the type of the ids and deletes the order data. After that, each part can be done on its own, except part F, which needs parts A and C, and part H, which needs parts A, C, F and G:

- **A. IPN and payments to review:** code `99` when the server fails, and suspicious transactions.
- **B. Reconciliation:** ask VNPay when no result arrived.
- **C. Admins and the order status:** admins can only cancel unpaid orders.
- **D. Cart:** no duplicates, no lost courses, and courses that cannot be bought are marked.
- **E. Email change:** older orders can still be paid.
- **F. Why an order failed:** the API returns `failure_code`, so students know what to do.
- **G. UUID ids:** change `id` of `orders` and `payment` from numbers to UUIDs.
- **H. SePay:** pay with a bank transfer QR code, next to VNPay. This whole part is at the end of the file.

| API | Endpoint | Who | Change |
|---|---|---|---|
| IPN | `GET /api/v1/payments/vn-pay-ipn` | VNPay | Returns `99` when the server fails |
| Callback | `GET /api/v1/payments/vn-pay-callback` | Students | New error `payment_under_review` |
| Get a payment link | `POST /api/v1/payments/vn-pay` | Students | Still works after an email change |
| Payments to review | `GET /api/v1/admin/payments/reviews` | Admins | **New** |
| Decide on a payment | `PUT /api/v1/admin/payments/{paymentId}/review` | Admins | **New** |
| Refund list | `GET /api/v1/admin/payments/refunds` | Admins | `student_email` is the current email |
| Change an order status | `PUT /api/v1/admin/orders/{orderId}/status` | Admins | Can only cancel a `PENDING` order |
| View orders | `GET /api/v1/orders/user`, `/orders/user/status/{status}`, `/admin/orders/paging` | As today | Adds `failure_code`. The admin list also adds `reason_failed` |
| View the cart | `GET /api/v1/carts` | Students | Adds `availability` |
| Add to cart | `POST /api/v1/carts/add-to-cart/course/{courseId}` | Students | Adds `availability`. Creates no duplicates |
| Place an order | `POST /api/v1/orders` | Students | No longer clears the cart. Returns the order id as a UUID |
| Every API with an order id or payment id | The APIs above, and `PUT /api/v1/admin/payments/{paymentId}/refunded` | As today | The id is a UUID string instead of a number |

## Context

These problems were reproduced with PostgreSQL on `dev` (`db8c9b2`), except the ones marked "from the code".

- **A student is charged but the order fails.** VNPay's code 07 means that the money was taken but the transaction is suspicious. The order becomes `FAILURE`, and nobody is told.
- **A lost result stays lost.** If neither the IPN nor the callback arrives, nothing asks VNPay again (from the code).
- **A server failure during an IPN returns `internal_error`,** without an `RspCode`. VNPay's documentation does not say whether it calls again in that case.
- **Admins can set any order status.** A cancelled order still gets a payment link, and a paid order can be set to `FAILURE`. If an order was set to `SUCCESS` by hand and the student then pays twice, the refund is not recorded.
- **Adding a course to the cart twice at once creates 2 rows.** After that, adding the course again returns `internal_error`.
- **Ordering one course empties the whole cart,** except "buy later" courses. After a failed payment, the student has to find and add them again.
- **One course that cannot be bought blocks the whole order,** and the cart does not show which one it is.
- **Students cannot see why an order failed.** A `FAILURE` order may have expired, been replaced or be under review, but the API does not return the reason.
- **After an email change, older orders return `payment_not_found`** when asking for a link, because `payment` stores the email used when ordering.
- **Order ids are increasing numbers,** so anyone who places an order can estimate how many orders there are (from the code).

## Decisions

- A suspicious payment does not give access to the course until an admin accepts it.
- The cart keeps its courses until they are paid for.
- Admins can only cancel unpaid orders. They cannot set an order to `SUCCESS`.
- Without a result, VNPay is asked right after the order expires, then every 10 minutes, for about 1 hour. After that, an admin decides.
- Courses that cannot be bought stay in the cart and are marked.
- The order and payment statuses stay the same. `failure_code` tells the failures apart.
- `id` of `orders` and `payment` becomes a UUID itself. The existing order data is not needed, so it is deleted.

## Terms

- **Has a result:** the system received the outcome of the payment from the IPN, the callback or reconciliation.
- **Reconciliation:** calling VNPay's `querydr` API to ask for the outcome of a payment.
- **To review:** a payment that the system cannot decide on, waiting for an admin to check it on VNPay's merchant portal.

## Do

- Miss no money that a student paid, even when both the IPN and the callback are lost.
- List suspicious payments, so that an admin can decide on them.
- Let only payments decide which orders are `SUCCESS`.
- Keep the cart until the payment succeeds, and show which courses cannot be bought.
- Link payments to students by id instead of email.
- Tell students why an order failed, above all when they should not pay again.
- Use ids that cannot be guessed for orders and payments.
- Store which admin decided on a payment or a transaction.
- Update `docs/main-flows.md` and `docs/system-design` once, after the last part.

## Don't

- Don't add order or payment statuses. `failure_code` is enough to tell the failures apart.
- Don't return `reason_failed` to students. It is free text and may hold an admin's internal note.
- Don't call VNPay's refund API.
- Don't change the signature check, the amount check, or the codes `00`, `01`, `02`, `04` and `97` returned to VNPay.
- Don't call VNPay while a transaction is open.
- Don't let admins give away courses or mark orders as paid by hand.
- Don't move a "buy later" course back to "buy now" when the student adds it again. The result stays as today.
- Don't remove courses that cannot be bought from the cart automatically.
- Don't send emails or notifications.
- Don't fix the other minor findings of the review: best sellers count failed orders, and the admin order list has no fixed order.
- Don't add a `public_id` column, and don't change the ids of other tables, including `order_detail`.
- Don't convert old orders to the new ids.
- Don't add dependencies to `pom.xml`.

## Rules

### A. IPN and payments to review

1. Any unexpected failure while handling an IPN returns HTTP 200 with `{"RspCode": "99", "Message": "Unknown error"}`, and nothing is saved. The next call is handled like the first one.
2. A result whose `vnp_TransactionStatus` or `vnp_ResponseCode` is `07` puts the payment on the review list with the reason `SUSPECTED_FRAUD`. If `vnp_TransactionStatus` is `04` (the bank took the money, but the transaction did not succeed at VNPay), the reason is `REVERSED`.
3. A payment to review has the status `FAILED`, its `PENDING` order becomes `FAILURE`, and the student does not get the course yet. The bank transaction number is stored if there is one. The IPN returns `00`, and the callback returns `payment_under_review`.
4. The money of a payment to review does not count as revenue until an admin accepts it.
5. If VNPay reports success later, the payment becomes `COMPLETED` as in rule 004-8 and leaves the list by itself.
6. `GET /admin/payments/reviews` lists the oldest first, with pages like the refund list.
7. The admin decides with `decision`:
   - `ACCEPT`: the money was received. The payment becomes `COMPLETED` and continues like a late payment (rules 004-8 to 004-12), including the amount to refund. The payment date is the time of the decision.
   - `CLOSE`: the money was not received, or the admin refunded it at VNPay. The statuses of the order and the payment stay the same.

   The id of the admin is stored with the decision. No API returns it.
8. A payment that is not on the list returns `payment_not_in_review`, also when it was already decided. An unknown payment returns `payment_not_found`. A missing `decision` returns `bad_request`.
9. After `CLOSE`, another 07 or 04 report from VNPay does not reopen the payment. A success report still follows rule 5.

### B. Reconciliation

10. The system reconciles every payment that got a link, is past its `expires_at` and has no result. This includes expired orders, orders replaced by a new one and orders cancelled by an admin, because an old VNPay page may still accept money.
11. The first check runs within about 1 minute after `expires_at`. Without a conclusion, it is repeated every 10 minutes, up to 7 checks in total, which takes about 1 hour.
12. Orders still expire as in rule 011-16, without waiting for reconciliation. If reconciliation finds that an expired order was paid, the order becomes `SUCCESS`.
13. Outcomes:

| VNPay's answer | Result |
|---|---|
| Success (`00`), right amount | `COMPLETED`, as with an IPN |
| Success (`00`), wrong amount | To review, reason `AMOUNT_MISMATCH` |
| `07` or `04` | To review, as in rules 2 and 3 |
| Failed transaction (`02`), or no such transaction (`vnp_ResponseCode` is `91`) | Has a result: not paid. No more checks |
| Not finished (`01`) | Check again. If the 7th check says the same, it counts as not paid |
| Timeout, network error, wrong signature or any other code | Check again. If the 7th check ends the same way, to review, reason `NO_ANSWER` |

14. VNPay's answer is used only when its signature, `vnp_TmnCode` and `vnp_TxnRef` are all correct.
15. A failed check of one payment does not stop the others. Each call has a timeout of 10 seconds.
16. The time of the first link is stored. Later links reuse exactly that `vnp_CreateDate`, because `querydr` needs it to find the transaction.

### C. Admins and the order status

17. Admins can only change an order from `PENDING` to `FAILURE`, which cancels it. Anything else returns `invalid_order_status`.
18. `status` and `reason` are required. `reason` has 1 to 255 characters and is not blank. Otherwise the response is `bad_request`. `GET /admin/orders/paging` returns the reason as `reason_failed`, so that an admin can answer a student. The student APIs never return it.
19. Cancelling an order also sets its payment to `FAILED`, so it cannot get a link any more (`payment_already_processed`).
20. An order whose money has arrived, but which is not `SUCCESS` yet, cannot be cancelled either.
21. Money that arrives after an admin cancelled the order still follows rule 004-8: the order becomes `SUCCESS` and the student gets the course.
22. An unknown order returns `order_not_found`.

### D. Cart

23. A student has at most one row per course. Adding it again, also at the same time, returns the existing row.
24. Placing an order does not change the cart. When the order becomes `SUCCESS`, its courses are removed from the cart, including "buy later" ones. Other courses stay.
25. A failed, expired or cancelled order does not change the cart.
26. Each cart row has an `availability`:

| Value | Meaning |
|---|---|
| `AVAILABLE` | Can be bought |
| `OWNED` | The student already has this course |
| `NOT_ON_SALE` | The course is no longer `PUBLISHED` |

If the last two both apply, the value is `OWNED`.

27. `POST /orders` still refuses the whole order when one course cannot be bought, as in rule 009-37. The client sends only `AVAILABLE` courses.
28. The number of SQL statements of `GET /carts` does not grow with the number of courses in the cart.

### E. Email change

29. A payment belongs to a student by id. Changing the email does not affect getting a link.
30. The refund list and the review list show the student's current email.
31. Another student who takes the old email cannot see or pay the previous owner's orders.

### Concurrent requests

32. When the IPN, the callback, reconciliation and an admin handle one payment at once, it counts once and the student is enrolled once. Reconciliation does not overwrite a result that arrived before it.
33. Two admins decide on the same payment at once: one succeeds, the other gets `payment_not_in_review`.
34. An admin cancels an order at the moment the money arrives: the order always ends as `SUCCESS`.
35. None of these cases returns `internal_error`.

### F. Why an order failed

36. A `FAILURE` order has a `failure_code`. For `PENDING` and `SUCCESS` orders it is null:

| Value | When | The student should |
|---|---|---|
| `PAYMENT_FAILED` | VNPay reported a failure, or the student cancelled the payment | Order again |
| `EXPIRED` | Not paid in time (rule 011-16) | Order again |
| `REPLACED` | Replaced by a new order, or the course was bought with another order | Use the other order |
| `CANCELLED_BY_ADMIN` | An admin cancelled it (rule 17) | Contact an admin |
| `UNDER_REVIEW` | The payment is waiting for a review | Wait, and not pay again |

37. When a payment enters the review list, its order gets `UNDER_REVIEW`, even if it had another value before. An order that is already `SUCCESS` does not change.
38. After `CLOSE`, `failure_code` is `PAYMENT_FAILED`. When an order becomes `SUCCESS`, `failure_code` becomes null.
39. `failure_code` is for display only. A student can still order the course of an `UNDER_REVIEW` order again. If they pay twice, rule 004-10 applies.

### G. UUID ids

40. `id` of `orders` and `payment` is a UUIDv7 that the server creates when saving, stored in PostgreSQL's `uuid` type. `order_id` in `order_detail` and `payment` changes with it. The ids of other tables stay numbers.
41. In JSON and URLs, the id is a UUID string with hyphens. `POST /orders` returns this string in `data`.
42. A malformed id returns `bad_request`. A well-formed id that does not exist returns `order_not_found` or `payment_not_found`.
43. A UUID does not replace the permission check. A student who asks for a link for someone else's order still gets `payment_not_found`.
44. `vnp_OrderInfo` is the order id without hyphens, because VNPay allows no special characters in this field. `vnp_TxnRef` does not change.
45. The change deletes all existing orders, order details and payments. Students keep the courses they already have. Carts, coupons, promotions, courses and accounts do not change.

## Error codes

There are 3 new codes, all with `status` `"400"`:

| Code | `message` |
|---|---|
| `payment_under_review` | `Your payment is being checked. Please do not pay again` |
| `payment_not_in_review` | `Payment 01a2b656-d651-7f02-8b3d-91c4e07a52f6 is not waiting for a review` |
| `invalid_order_status` | `Order 01a2b656-d650-7c44-9d0a-3f6b2e81c7d5 cannot change from SUCCESS to FAILURE` |

## Data

| Table | Change |
|---|---|
| `orders`, `payment` | `id` changes from `bigint` to `uuid` |
| `order_detail`, `payment` | `order_id` changes from `bigint` to `uuid` |
| `payment` | Add `student_id bigint`, which replaces `student_email` |
| `payment` | Add `link_created_at timestamp`: when the first link was created, null without a link |
| `payment` | Add `result_at timestamp`: when the result arrived, null without a result |
| `payment` | Add `last_check_at timestamp`, `check_count integer`: the last reconciliation and the number of checks |
| `payment` | Add `review_reason varchar(30)`, `reviewed_at timestamp`, `reviewed_by bigint`: why a review is needed, when an admin decided, and the id of that admin |
| `orders` | Add `failure_code varchar(30)`, null unless the order failed |
| `cart` | Constraint `uk_cart_student_course` on `(student_id, course_id)` |

A payment is waiting for a review when `review_reason` is set, `reviewed_at` is null and the status is not `COMPLETED`.

### Script for part G

**`docs/sql/change_order_ids_to_uuid.sql`** deletes the order data and cannot be undone. `ddl-auto: update` cannot change a column's type, and the old version does not work with the new type, so follow this order:

1. Stop the server.
2. Back up the database.
3. Run the script.
4. Deploy and start the new version.

```sql
-- DELETES all orders, order details and payments. Back up the database and stop the app first.
-- Running it again changes nothing, because it stops once orders.id is a uuid.
DO $$
BEGIN
    IF (SELECT data_type FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'orders' AND column_name = 'id') = 'uuid' THEN
        RAISE NOTICE 'The ids are already uuid, nothing to do';
        RETURN;
    END IF;

    -- Stored events hold numeric order ids, which the new version cannot read.
    DELETE FROM public.event_publication
    WHERE event_type IN (
        'com.backend.elearning.payment.api.PaymentCompletedEvent',
        'com.backend.elearning.payment.api.PaymentFailedEvent',
        'com.backend.elearning.order.api.OrderCompletedEvent');

    DELETE FROM public.payment;
    DELETE FROM public.order_detail;
    DELETE FROM public.orders;

    -- CASCADE drops the foreign keys that point to orders.id. They are added again below.
    ALTER TABLE public.orders DROP CONSTRAINT orders_pkey CASCADE;
    ALTER TABLE public.payment DROP CONSTRAINT payment_pkey;

    ALTER TABLE public.orders ALTER COLUMN id DROP IDENTITY IF EXISTS;
    ALTER TABLE public.orders ALTER COLUMN id DROP DEFAULT;
    ALTER TABLE public.payment ALTER COLUMN id DROP IDENTITY IF EXISTS;
    ALTER TABLE public.payment ALTER COLUMN id DROP DEFAULT;
    DROP SEQUENCE IF EXISTS public.orders_id_seq;
    DROP SEQUENCE IF EXISTS public.payment_id_seq;

    -- The tables are empty, so USING only satisfies PostgreSQL and converts no row.
    ALTER TABLE public.orders ALTER COLUMN id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.payment ALTER COLUMN id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.payment ALTER COLUMN order_id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.order_detail ALTER COLUMN order_id TYPE uuid USING NULL::uuid;

    ALTER TABLE public.orders ADD CONSTRAINT orders_pkey PRIMARY KEY (id);
    ALTER TABLE public.payment ADD CONSTRAINT payment_pkey PRIMARY KEY (id);
    ALTER TABLE public.order_detail ADD CONSTRAINT fk_order_detail_order
        FOREIGN KEY (order_id) REFERENCES public.orders (id);
    ALTER TABLE public.payment ADD CONSTRAINT fk_payment_order
        FOREIGN KEY (order_id) REFERENCES public.orders (id);
END $$;
```

- The script was run on PostgreSQL 15 with `elearning_data.sql`: 32 orders, 36 details and 27 payments were deleted, while enrollments, carts, coupons, courses and students kept their number of rows. A second run, with new orders in place, deleted nothing.
- Going back to the old version requires restoring the backup.
- The script of spec 011 and the one below work after this script. They fill in data for orders created after part G.

### Script for parts A to F

**Before the deployment, find orders whose status does not match their payment** and check them by hand, because admins cannot correct them through the API afterwards:

```sql
SELECT o.id, o.status, p.status AS payment_status
FROM public.orders o
LEFT JOIN public.payment p ON p.order_id = o.id
WHERE (o.status = 'SUCCESS' AND (p.id IS NULL OR (p.txn_ref IS NOT NULL AND p.status <> 'COMPLETED')))
   OR (o.status <> 'SUCCESS' AND p.status = 'COMPLETED');
```

**`docs/sql/add_payment_checks.sql`**: run it **before** the deployment, and again **right after** it, to fill `student_id` and `failure_code` for orders that changed in between.

```sql
BEGIN;

ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS student_id bigint;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS link_created_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS result_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS last_check_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS check_count integer NOT NULL DEFAULT 0;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS review_reason varchar(30);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_by bigint;

UPDATE public.payment p
SET student_id = o.student_id
FROM public.orders o
WHERE o.id = p.order_id AND p.student_id IS NULL;

ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS failure_code varchar(30);

UPDATE public.orders
SET failure_code = CASE
    WHEN reason_failed LIKE 'Replaced by order %' THEN 'REPLACED'
    WHEN reason_failed = 'Expired' THEN 'EXPIRED'
    WHEN coalesce(reason_failed, '') IN ('', 'Transaction unsuccessful') THEN 'PAYMENT_FAILED'
    ELSE 'CANCELLED_BY_ADMIN'
END
WHERE status = 'FAILURE' AND failure_code IS NULL;

-- Keeps the oldest row of each course. It stays in the cart if any of the copies was not "buy later".
UPDATE public.cart c
SET buy_later = false
WHERE c.buy_later AND EXISTS (
    SELECT 1 FROM public.cart d
    WHERE d.student_id = c.student_id AND d.course_id = c.course_id AND NOT d.buy_later);

DELETE FROM public.cart c
USING public.cart d
WHERE d.student_id = c.student_id AND d.course_id = c.course_id AND d.id < c.id;

ALTER TABLE public.cart DROP CONSTRAINT IF EXISTS uk_cart_student_course;
ALTER TABLE public.cart ADD CONSTRAINT uk_cart_student_course UNIQUE (student_id, course_id);

COMMIT;
```

- The script was run twice on PostgreSQL 15 with `elearning_data.sql` and some duplicate cart rows. The duplicates were merged, every payment had a `student_id`, failed orders had the right `failure_code`, and the second run changed nothing. `reviewed_by` was added after that test, so run the script again before using it.
- Between the script and the deployment, the old version may return `internal_error` when a student adds a course twice at once. The data stays correct.
- Once the new version runs well, remove the old column with `ALTER TABLE public.payment DROP COLUMN IF EXISTS student_email;`. Don't do it earlier, because the old version needs the column after a rollback.

## Example

`GET /api/v1/admin/payments/reviews`, one entry:

```json
{
  "payment_id": "01a2b656-d651-7f02-8b3d-91c4e07a52f6",
  "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
  "student_email": "student@example.com",
  "amount": 396000,
  "reason": "SUSPECTED_FRAUD",
  "txn_ref": "fb79a3acbeb04a7da1e3fe58e66e075e",
  "bank_tran_no": "VNP14514775",
  "result_at": "27/12/2026 10:15:30"
}
```

`bank_tran_no` can be null. Admins find the transaction on VNPay's merchant portal with `txn_ref`.

`PUT /api/v1/admin/payments/01a2b656-d651-7f02-8b3d-91c4e07a52f6/review`:

```json
{ "decision": "ACCEPT" }
```

`GET /api/v1/orders/user`, part of one order:

```json
{ "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5", "status": "FAILURE", "failure_code": "UNDER_REVIEW", "total_price": 396000 }
```

`GET /api/v1/carts`, one entry. `course` keeps all its current fields:

```json
{
  "id": 1,
  "course": { "id": 1, "title": "Spring Boot", "price": 200000 },
  "buy_later": false,
  "availability": "NOT_ON_SALE"
}
```

## Notes for planning

- **Rule 1:** catch in the controller, outside the transaction, so that failures at commit are caught too. Log the failure. Catching `Exception` is right here, because it converts the failure to VNPay's format.
- **Rule 2:** `PaymentServiceImpl.applyResult` treats every code other than `00` as a failure today. The IPN and reconciliation should share this method.
- **Rule 4:** the revenue statistics add up every payment with a `pay_date`, whatever its status. So set `pay_date` only when a payment becomes `COMPLETED`.
- **Rules 7 and 69:** the token holds the admin's email, so look up the id through `identity`. Part A comes before part E, so allow `payment` to use `identity` in part A already.
- **Rules 10 and 11:** add a job in `payment` that runs every minute. Jobs with a `fixedDelay` share one thread, so slow calls to VNPay would hold up order expiry and `PurchaseEventRetry`. Run the calls on another thread, and don't start a run while the last one is still going. The API address belongs in the configuration, next to `payment.vnPay.url`, and must be in the same environment, sandbox or production.
- **Rule 13:** [`querydr` documentation](https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr&refund.html). It is a JSON `POST` to `/merchant_webapi/api/transaction`. Its signature joins the values with `|`, unlike the payment link. `vnp_RequestId` must not repeat within a day. `vnp_TransactionDate` is `link_created_at`.
- **Rules 14 and 32:** call VNPay first. Only then open the transaction, lock the `payment` row and check the result again.
- **Rules 13 and 14:** VNPay's documentation does not show whether a `91` answer is signed. Try it on the sandbox before writing part B. If it is not signed, every link that was never opened ends on the review list with `NO_ANSWER`.
- **Rule 16:** use Vietnam time as in rule 011-35. `createVNPayPayment` is `readOnly` today, which has to go, and it must lock the `payment` row.
- **Rules 17 to 20 and 34:** lock the student first, then `payment`, in the same order as `EarlierOrders`.
- **Rule 23:** lock the student with `findEntityByEmailForUpdate` before checking. The database constraint is a second safety net, and must be declared on the entity too.
- **Rule 24:** remove the rows in `PaymentCompletedEventListener`, which already locks the student. The 0đ orders of spec 011 pass through it as well.
- **Rule 26:** `EnrollmentLookup` needs a method that takes several ids, and `CourseService` has to tell which courses are on sale.
- **Rules 29 and 30:** the `payment` module may only use `common` today. Allow `identity` too. This creates no cycle, because `identity` also uses only `common`.
- **Rule 36:** declare the enum in `order`. Students and admins share `OrderVM` today. The admin list needs a record of its own, because only admins get `reason_failed` (rule 18).
- **Rules 37 and 38:** `payment` must not call `order`, so publish an event, like `PaymentFailedEvent`. The listener locks the student, then checks that the order is not `SUCCESS` and that the payment is still in the expected state, because events can arrive late. Add the new events to `PurchaseEventRetry.isPurchase`, otherwise failures are not retried.
- **Rule 40:** use Hibernate's `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, which the current version already has. `LoginSession` already uses a `UUID` id. PostgreSQL 15 has no function that creates a UUIDv7, so the server has to create the id.
- **Rule 40:** change `Long` to `UUID` in the repositories, services, controllers, `PaymentRequestVM`, `RefundVM`, `OrderVM`, and the three events `PaymentCompletedEvent`, `PaymentFailedEvent` and `OrderCompletedEvent`. In `OrderCompletedEvent`, `studentId` and `courseIds` stay `Long`.
- **Rule 42:** `GlobalExceptionHandler` already returns `bad_request` for parameters and JSON of the wrong type, so no code is needed.

## Done when

### A. IPN and payments to review

- [ ] The database fails during an IPN: the response is `99` and the payment stays `PENDING`. The next call returns `00` and the student gets the course.
- [ ] Codes 07 and 04 from the IPN: the payment is on the list with the right reason, the order is `FAILURE`, the student does not have the course, and the IPN returns `00`.
- [ ] The callback with code 07 returns `payment_under_review`. Code 24 (cancelled by the student) still returns `payment_failed` and is not listed.
- [ ] Revenue does not change with a payment to review, and grows after `ACCEPT`.
- [ ] `ACCEPT`: the order is `SUCCESS` and the student gets the course. If the student already bought that course with another order, the whole amount is on the refund list.
- [ ] `CLOSE`: the payment leaves the list and the order status does not change. Another 07 from VNPay does not reopen it, and a `00` still makes the order `SUCCESS`.
- [ ] `ACCEPT` and `CLOSE` store the id of the admin.
- [ ] A second decision returns `payment_not_in_review`. An unknown id returns `payment_not_found`. A missing `decision` returns `bad_request`.
- [ ] Students and instructors get `unauthorized` from the two new APIs. Anonymous callers get `unauthenticated`.

### B. Reconciliation

The tests use a fake VNPay server.

- [ ] The student paid, but the IPN and the callback are lost: after expiry and reconciliation, the order is `SUCCESS` and the student has the course.
- [ ] The same works for an order replaced by a new one, and for one cancelled by an admin.
- [ ] Every row of the table in rule 13 has a test, including the 7th check.
- [ ] Payments without a link, not expired yet or with a result are not checked.
- [ ] An answer with a wrong signature, or for another transaction, does not complete an order.
- [ ] A payment that times out does not block the other payments of the same run.
- [ ] An IPN that arrives during the call to VNPay: one enrollment, and no wrong refund.
- [ ] Two links for one order have the same `vnp_CreateDate`.
- [ ] The real `querydr` was tried on the sandbox with a successful transaction and an abandoned link.

### C. Admins and the order status

- [ ] Cancelling a `PENDING` order: the order is `FAILURE` with the reason, the payment is `FAILED`, and asking for a link returns `payment_already_processed`.
- [ ] Every other pair of statuses, and a `PENDING` order whose money has arrived, returns `invalid_order_status` and changes nothing.
- [ ] A missing `status`, a blank `reason` or one longer than 255 characters returns `bad_request`. An unknown id returns `order_not_found`.
- [ ] Money that arrives after the cancellation: the order is `SUCCESS` and the student has the course.

### D. Cart

- [ ] Two requests add the same course at once: both succeed and the cart has one row.
- [ ] The cart has A and B, and the student orders A: the cart still has A and B. After the payment, only B is left. After a failed payment, both are still there.
- [ ] A "buy later" course that was bought is removed from the cart. The same goes for a 0đ order.
- [ ] `availability` is right for all 3 values, and is `OWNED` for an owned course that is no longer on sale.
- [ ] A cart with 1 course and one with 10 use the same number of SQL statements.

### E. Email change

- [ ] Ordering, changing the email, getting a link and paying succeeds.
- [ ] The refund list and the review list show the new email.
- [ ] Another student who uses the old email gets `payment_not_found` for that order.

### F. Why an order failed

- [ ] Every value of `failure_code` has a test, and is right in all 3 order APIs.
- [ ] `PENDING` and `SUCCESS` orders have a null `failure_code`, also an `EXPIRED` order that was paid late.
- [ ] A `REPLACED` or `EXPIRED` order whose payment needs a review becomes `UNDER_REVIEW`. `ACCEPT` makes it null, and `CLOSE` makes it `PAYMENT_FAILED`.
- [ ] A review event that arrives after the order is `SUCCESS` does not change the order. A failed event is retried.
- [ ] The admin order list returns `reason_failed`. The student APIs do not.

### G. UUID ids

- [ ] Placing an order returns a UUIDv7. It works for getting a link, paying, viewing and cancelling the order, and marking a refund.
- [ ] A malformed id returns `bad_request` in the URL, in the `orderId` parameter and in JSON. An unknown UUID returns `order_not_found` or `payment_not_found`.
- [ ] Another student who asks for a link for that order gets `payment_not_found`.
- [ ] `vnp_OrderInfo` has no hyphens, and the signature of the link is still accepted on the sandbox.
- [ ] A failed event is stored with the UUID, the retry succeeds and the student gets the course.
- [ ] After the script, the server starts and orders can be placed on the old database. The other tables keep their number of rows. A second run does not delete new orders.

### General

- [ ] Rules 32 to 35 hold when the requests run at the same time on PostgreSQL.
- [ ] The script merges duplicate cart rows correctly, and running it again changes nothing.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.
- [ ] After the last part, `docs/main-flows.md` and `docs/system-design` match the code.

## Impact on existing work

- **The website's cart** keeps the courses after ordering, until they are paid for. The website has to use `availability` to send only courses that can be bought.
- **The payment result page** needs a message for `payment_under_review`.
- **The student's order page** needs a message per `failure_code`, and should not offer to order again for `UNDER_REVIEW`.
- **The admin order page** has to drop `PENDING` and `SUCCESS` as choices, and require a reason.
- **Admins** should check the review list regularly, because no message is sent.
- **An order can go from `FAILURE` to `SUCCESS`** about 1 minute after it expired, when reconciliation finds the payment.
- **The website** has to change the type of order and payment ids from number to string, and must not sort orders by id.
- **Order history, revenue, best sellers and the refund list** start from zero after part G. If the refund list still holds real refunds, pay them before running the script.
- **The coupon uses** of spec 011 also start again, because they are counted from orders.
- **A VNPay page that is open while the script runs** no longer has a matching payment. Run the script when nobody is paying.
- **Spec 011** has a few examples with numeric order ids. The code uses UUIDs, and the rules of spec 011 do not change.

## Settled questions

thuan agreed to all 5 suggestions, to adding `failure_code` (part F), and to changing the ids themselves to UUIDs (part G).

1. **Does a suspicious payment (code 07) give access to the course right away?** No, an admin decides first (rules 3 and 7).
2. **Does the cart keep its courses until they are paid for?** Yes (rule 24).
3. **Can admins only cancel unpaid orders?** Yes (rule 17). Confirming manual bank transfers or giving away courses would be a separate feature.
4. **How long is VNPay asked again?** Right after expiry, then every 10 minutes, for about 1 hour (rule 11). If VNPay still does not answer, an admin decides.
5. **Are courses that cannot be bought removed from the cart automatically?** No, they are only marked (rule 26).

After the check against the code, thuan also decided:

6. **How is this spec delivered?** Spec 011 is committed first. Then this spec gets its own branch, with a review after each step: G, then A with C and F, then B, then D with E, then H.
7. **Can admins read the reason of a cancelled order?** Yes, in the admin order list only (rule 18).
8. **Is it stored which admin decided?** Yes, for payments to review and for unmatched transactions (rules 7 and 69).
9. **Are the docs updated?** Yes, once, after the last part.

## Known risks, not covered

- **Two links with the same `vnp_TxnRef`.** VNPay requires this code to be unique within a day. It has not been tried on the sandbox whether the second link is refused. If it is, every link needs its own code, and each code has to be reconciled.
- **The limit on `querydr` calls:** the documentation mentions a limit (code 94) but gives no number. Code 94 counts as "check again".
- **Links created before the deployment** are not reconciled, because they have no `link_created_at`.
- **An enrollment that fails 10 times** is still only logged. Admins have no place to see it.
- **A student who orders again while the old payment is under review** may pay twice. `UNDER_REVIEW` only warns, it does not block. If an admin accepts the old payment, the extra amount goes to the refund list.
- **UUIDs are long and hard to read** when a student gives an admin their order number. If needed, a short order number for display can be added later.
- **A UUIDv7 contains its creation time.** Whoever has the id can tell when the order was created, but cannot guess the id of another order.

---

## Part H: Bank transfers through SePay

**Status:** Approved on 2026-12-27.
**Modules:** `payment`, `order`, `common` (security)
**Do after:** part A of spec 011, and parts A, C, F and G of this spec. Part H uses `expires_at`, `failure_code`, the review list and the UUID ids.

The rules are numbered from 46.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Get a QR code | `POST /api/v1/payments/sepay` | Students | **New** |
| Webhook | `POST /api/v1/payments/sepay-webhook` | SePay | **New**, protected by an API key |
| Ask for the order status | `GET /api/v1/orders/{orderId}/status` | Students | **New** |
| Unmatched transactions | `GET /api/v1/admin/payments/transactions` | Admins | **New** |
| Handle a transaction | `PUT /api/v1/admin/payments/transactions/{transactionId}` | Admins | **New** |
| Payments to review | `GET /api/v1/admin/payments/reviews` | Admins | Adds `method`, `received_amount` |
| Refund list | `GET /api/v1/admin/payments/refunds` | Admins | Adds `method` |
| VNPay's IPN, callback and reconciliation | As today | VNPay, students | Record a double payment |

### Part H: Context

- Today students can only pay through VNPay. The steps after a payment (order succeeds, enrollment, retries) run on the `PaymentCompletedEvent` event, so SePay can reuse them.
- A bank transfer differs from VNPay in three ways: the payer can type the amount and the content, the QR code does not expire by itself, and nothing sends the payer back to the website.
- `PaymentServiceImpl.applyResult` ignores all money that arrives after a payment is `COMPLETED`. That is right with one gateway, but with two gateways a double payment is lost (from the code).

### Part H: Decisions

- Unpaid orders expire after 15 minutes, also with SePay (chosen by thuan on 2026-12-27, instead of the 24 hours of the first request).
- An API key protects the webhook.
- SePay's transaction id is stored, so nothing is handled twice.
- A regex finds the code in the transfer content.
- The work runs through a queue, not inside the webhook.
- The money goes to TPBank (answered by thuan on 2026-12-27), straight to the main account, without a virtual account.

### Part H: Terms

- **Payment code (`payment_code`):** a short code in the transfer content, for example `EL7K2M9QX4TB`. Each code belongs to exactly one payment, and so to one order.
- **Transaction:** money that really arrived in the account, once. A payment can receive several transactions.
- **Unmatched transaction:** a transaction that the system cannot use for an order by itself, waiting for an admin.

### Part H: Do

- Let students pay with a bank transfer QR code, next to VNPay.
- Complete the order automatically when the right amount arrives.
- Miss no money that reaches the account, also with wrong content, a wrong amount, a late transfer or a double payment.

### Part H: Don't

- Don't replace VNPay, and don't change how students pay through VNPay.
- Don't add RabbitMQ, Kafka or any other dependency to `pom.xml`.
- Don't add a `PROCESSING` status. An order waiting for money stays `PENDING`.
- Don't add a job that cancels orders. The job of rule 011-16 already does this.
- Don't refund or send money automatically.
- Don't add up several short transfers to complete an order automatically.
- Don't call SePay's API to find lost webhooks (question 3 of part H).
- Don't store the account balance (`accumulated`).
- Don't send emails or notifications.

### Part H: Rules

#### Get a QR code

46. `POST /payments/sepay` takes an `order_id`, and returns the link of the QR image, the bank, the account number, the account name, the amount, the transfer content and `expires_at`.
47. The errors are the same as for a VNPay link: `payment_not_found` for an unknown order or someone else's, `order_expired` after the expiry, `payment_already_processed` when the payment is no longer `PENDING`, and `bad_request` without an `order_id`.
48. `payment_code` is created with the first QR code. Asking again, also at the same time, returns the same code.
49. The code is the prefix `EL` and 10 random characters, only capital letters and digits, without `0`, `O`, `1` and `I`, which are easy to mistype. The prefix is in the configuration.
50. The order id is not used as the content. A UUID without hyphens has 32 characters, and SePay accepts at most 30 after the prefix ([documentation](https://developer.sepay.vn/en/sepay-webhooks/cau-hinh-ma-thanh-toan)).
51. One order can get both a VNPay link and a QR code. The money that arrives first completes the order, and later money follows rule 65.

#### Webhook

52. The request needs the header `Authorization: Apikey <key>` with the configured key. Without it, or with a wrong key, the response is HTTP 401 and nothing is saved.
53. Once the transaction is saved, the response is HTTP 200 with exactly `{"success": true}`. Finding and completing the order happens afterwards.
54. A webhook that repeats a saved `id`, also at the same time, still gets `{"success": true}` and changes nothing.
55. Outgoing money (`transferType` is not `in`), and money to another account than the configured one, gets `{"success": true}` and is not saved. A wrong account is logged as a warning.
56. When the server fails, the response is HTTP 500 with `{"success": false}`, and nothing is saved. SePay only repeats a webhook when the HTTP status is not 2xx, so errors with HTTP 200, as in the other APIs, cannot be used here.
57. An unreadable body, or one without `id`, `transferType`, `transferAmount`, `accountNumber` or `transactionDate`, gets HTTP 400 with `{"success": false}`.

#### Find and complete the order

58. The code is searched in `code` and `content`: change to capitals, remove everything that is not a letter or digit, then find every part that matches `EL[0-9A-Z]{10}`. Only codes that exist in the database count.
59. If exactly one code is found, its payment is used. With no code, or with two or more different codes, the transaction becomes unmatched with the reason `NO_CODE`.
60. Right amount: the payment becomes `COMPLETED` with the `method` `SEPAY`, and continues as in rules 004-8 to 004-12. The payment date is `transactionDate`, and the bank transaction number is `referenceCode`.
61. Rule 60 also applies when the order has expired, was replaced, was cancelled by an admin or is under review. The order becomes `SUCCESS` at its stored price.
62. Wrong amount, too little or too much: the payment goes on the review list with the reason `AMOUNT_MISMATCH`, as in rules 3 and 37. The student sees the `failure_code` `UNDER_REVIEW`. `received_amount` is the total of the wrong-amount transactions that are not decided yet.
63. The admin decides with the API of rule 7. `ACCEPT` is for when the full amount was received, and the admin sends back any extra. `CLOSE` is for when the admin has returned the money. The `MISMATCHED` transactions of that payment become `APPLIED` or `CLOSED` accordingly.
64. After `CLOSE`, a new transaction with a wrong amount reopens the review. This differs from rule 9, because it is new money and not a repeated report.
65. Money that arrives when the payment is already `COMPLETED`: the transaction becomes unmatched with the reason `ALREADY_PAID`. This applies to:
    - A second transfer for the same order.
    - A success report from VNPay, through the IPN, the callback or reconciliation, for an order paid with SePay. VNPay still gets `02` as today, and the callback still reports success.
    - Earlier wrong-amount transactions of a payment, when another transaction then pays it in full.
66. A payment completed by SePay does not count as "has a result" from VNPay. If it got a VNPay link, reconciliation (part B) still asks, to find a double payment.
67. A failed step is retried every minute, up to 10 times, like today's purchase events. A transaction received more than 15 minutes ago and still not handled is shown as unmatched with the reason `PROCESSING_FAILED`.

#### Admins

68. `GET /admin/payments/transactions` lists the unmatched transactions, oldest first, with pages like the refund list.
69. The admin handles one with `decision`:
    - `ASSIGN` with an `order_id`: use the transaction for that order, as if the payer had written the right code (rules 60 to 62). Only for `NO_CODE` and `PROCESSING_FAILED`.
    - `CLOSE`: the admin returned the money, or it has nothing to do with courses. No order changes.

    The id of the admin is stored with the decision. No API returns it.
70. `ASSIGN` to a paid order returns `payment_already_processed`. An order without a payment returns `payment_not_found`. Neither changes anything.
71. A missing `decision`, `ASSIGN` without an `order_id`, and `ASSIGN` for an `ALREADY_PAID` transaction return `bad_request`.
72. A transaction that does not exist, or is no longer on the list, returns `transaction_not_found`.
73. The money of an unmatched transaction does not count as revenue.

#### Ask for the order status

74. `GET /orders/{orderId}/status` returns the `status` and `failure_code` of the order. An unknown order, or someone else's, returns `order_not_found`.
75. The website calls this API about every 3 seconds while it shows the QR code, and stops when the order is no longer `PENDING`. The student gets the course right after that, usually within seconds.

#### Concurrent requests

76. SePay and VNPay report success for one order at once: the order is completed once, and the other money is listed as `ALREADY_PAID`.
77. Money arrives at the moment the order expires or an admin cancels it: the order ends as `SUCCESS`.
78. Two admins handle one transaction at once: one succeeds, the other gets `transaction_not_found`.
79. An admin uses `ASSIGN` while the system is retrying: the money is used only once.

### Part H: Error codes

There is 1 new code, with the `status` `"400"`:

| Code | `message` |
|---|---|
| `transaction_not_found` | `Transaction 5 not found` |

The webhook does not use this error format (rules 52, 56 and 57).

### Part H: Data

| Table | Change |
|---|---|
| `payment` | Add `method varchar(20)`: `VNPAY` or `SEPAY`, null when not paid yet or for a 0đ order |
| `payment` | Add `payment_code varchar(20)`, unique, null until the first QR code |
| `payment_transaction` | New table, one row per transaction |

`payment_transaction` stores every SePay transaction. VNPay transactions are only stored for a double payment.

| Column | Meaning |
|---|---|
| `provider`, `provider_transaction_id` | The gateway and its transaction id. The pair is unique. For SePay it is the webhook's `id`, for VNPay it is `vnp_TransactionNo` |
| `payment_id` | The payment of the transaction, null when unknown |
| `amount`, `content`, `reference_code`, `paid_at` | The amount, content, reference and time from the bank |
| `status` | `RECEIVED`: waiting to be handled. `APPLIED`: used for an order. `MISMATCHED`: wrong amount, on the review list. `UNMATCHED`: on the unmatched list. `CLOSED`: closed by an admin |
| `reason` | `NO_CODE` or `ALREADY_PAID`, null when the status is not `UNMATCHED` |
| `received_at` | When the server received it |
| `handled_by` | The id of the admin who used `ASSIGN` or `CLOSE`, null otherwise |

**`docs/sql/add_sepay.sql`**: run it after the scripts of spec 011 and the scripts above, and before the deployment. It was run twice on PostgreSQL 16 with a reduced `payment` table: only `COMPLETED` payments above 0đ got `VNPAY`, and the second run changed nothing. `handled_by` was added after that test, so run the script again before using it:

```sql
BEGIN;

ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS method varchar(20);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS payment_code varchar(20);
ALTER TABLE public.payment DROP CONSTRAINT IF EXISTS uk_payment_payment_code;
ALTER TABLE public.payment ADD CONSTRAINT uk_payment_payment_code UNIQUE (payment_code);

UPDATE public.payment SET method = 'VNPAY' WHERE status = 'COMPLETED' AND amount > 0 AND method IS NULL;

CREATE TABLE IF NOT EXISTS public.payment_transaction (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    provider varchar(20) NOT NULL,
    provider_transaction_id varchar(50) NOT NULL,
    payment_id uuid REFERENCES public.payment (id),
    amount bigint NOT NULL,
    content text,
    reference_code varchar(255),
    paid_at timestamp(6) NOT NULL,
    status varchar(20) NOT NULL,
    reason varchar(30),
    received_at timestamp(6) NOT NULL,
    handled_by bigint,
    CONSTRAINT uk_payment_transaction_provider_id UNIQUE (provider, provider_transaction_id)
);

COMMIT;
```

### Part H: Configuration

**On the server:** the API key, account number, bank code, account name and code prefix. The API key and the account details come from environment variables, and the server does not start without them, like `PAYMENT_VNPAY_SECRET_KEY` today.

**On SePay's website:**

- Link the TPBank account. According to [SePay's documentation](https://developer.sepay.vn/en/sepay-webhooks/tai-khoan-ngan-hang), personal, household business and company TPBank accounts all get webhooks for money to the main account.
- **Do not set up a memo-based VA (TKP) for this account.** With TKP, the content also needs a code such as `TKP001`, which the QR code of this part does not contain.
- A webhook to `https://<domain>/api/v1/payments/sepay-webhook`, event type "money in", `application/json`, API Key authentication.
- **Turn on the automatic retry for server errors.** Without it, an HTTP 500 is not repeated.
- **Turn off "skip transactions without code".** If it is on, transfers with wrong content never reach the admin's list.
- Payment code structure: prefix `EL`, exactly 10 characters after it, type "digits and letters".

### Part H: Example

`POST /api/v1/payments/sepay` with `{ "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5" }`, the `data` part:

```json
{
  "qr_url": "https://vietqr.app/img?acc=0123499999&bank=TPBank&amount=396000&des=EL7K2M9QX4TB",
  "bank": "TPBank",
  "account_number": "0123499999",
  "account_name": "NGUYEN VAN A",
  "amount": 396000,
  "content": "EL7K2M9QX4TB",
  "expires_at": "27/12/2026 10:30:00"
}
```

SePay's webhook. SePay decides the field names, so they do not follow the project's `snake_case`:

```json
{
  "id": 92704,
  "gateway": "TPBank",
  "transactionDate": "2026-12-27 10:21:37",
  "accountNumber": "0123499999",
  "code": "EL7K2M9QX4TB",
  "content": "EL7K2M9QX4TB chuyen tien",
  "transferType": "in",
  "transferAmount": 396000,
  "accumulated": 19077000,
  "subAccount": null,
  "referenceCode": "FT26361000001",
  "description": ""
}
```

`GET /api/v1/admin/payments/transactions`, one row:

```json
{
  "id": 5,
  "provider": "SEPAY",
  "reason": "NO_CODE",
  "amount": 396000,
  "content": "chuyen tien mua khoa hoc",
  "reference_code": "FT26361000001",
  "order_id": null,
  "paid_at": "27/12/2026 10:21:37"
}
```

`PUT /api/v1/admin/payments/transactions/5`:

```json
{ "decision": "ASSIGN", "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5" }
```

### Part H: Notes for planning

- **Rule 46:** the server only builds the link and does not call `vietqr.app`. The student's browser loads the image from there.
- **Rule 52:** add `POST /api/v1/payments/sepay-webhook` to `permitAll` in `SecurityFilterChainConfig`, before the `/api/v1/payments/**` line. Compare the key with `MessageDigest.isEqual`. `JWTAuthenticationFilter` only reads `Bearer`, so it ignores `Apikey`.
- **Rules 53 and 67:** the queue is the event that Spring Modulith stores in PostgreSQL. Save the transaction and publish the event in one database transaction. Put the new event in `payment/api`, and add it to `PurchaseEventRetry.isPurchase` so that it is retried.
- **Rule 54:** use `INSERT ... ON CONFLICT DO NOTHING`, and publish the event only when a row was added.
- **Rules 53, 56 and 57:** return a record of its own like `VNPayIpnResponse`, not `ApiResponse`. Catch failures in the controller, outside the transaction. A body that cannot be read fails before the controller, and `GlobalExceptionHandler` answers it with HTTP 200 today, so it needs its own handling.
- **Rule 57:** the project's Jackson uses `SNAKE_CASE`, so the webhook's record has to declare `camelCase` naming. This is an outside format, not an API of the project.
- **Rule 58:** overlapping parts have to be found too, for example when the letters `el` stand right before the code. Use `(?=(EL[0-9A-Z]{10}))`.
- **Rules 60 to 65:** move the completion of a payment out of `applyResult` into a method that both gateways share. Lock the `payment` row first, then `payment_transaction`, everywhere.
- **Rule 65:** record a double VNPay payment when the result is a success, the payment is already `COMPLETED` and its `method` is `SEPAY`.
- **Rule 74:** `order` can read `orders` itself, without calling `payment`.

### Part H: Done when

#### Get a QR code

- [ ] A `PENDING` order returns the right amount, content and `expires_at`. The QR link has all 4 parameters.
- [ ] Two calls, and two calls at once, return the same code.
- [ ] Someone else's order, an expired order, a paid order and a missing `order_id` return the errors of rule 47.

#### Webhook

- [ ] A missing key, a wrong key and `Bearer <key>` get HTTP 401, and nothing is saved.
- [ ] Every needed field of SePay's sample payload is read correctly, and the response is exactly `{"success": true}`.
- [ ] The same `id` again, one after another and at once: one row in `payment_transaction`, one enrollment.
- [ ] Outgoing money and a wrong account number: a success response, nothing saved.
- [ ] The database fails: HTTP 500. When the webhook is repeated, the order succeeds.
- [ ] Broken JSON, and each missing required field: HTTP 400.

#### Find and complete the order

- [ ] The code is found when the content is in small letters, has spaces or punctuation inside the code, has text attached before and after the code, and when `code` is null.
- [ ] No code, an unknown code, and content with two existing codes: on the list with `NO_CODE`.
- [ ] Right amount: the order is `SUCCESS`, the student has the course, the course leaves the cart, and revenue grows by exactly that amount.
- [ ] Right amount after the order expired, was replaced or was cancelled: the order is `SUCCESS`.
- [ ] The student already has the course from another order: the money is on the refund list with the `method` `SEPAY`.
- [ ] 1đ too little and 1đ too much: the order is `FAILURE` with `UNDER_REVIEW`, the student does not have the course, and `received_amount` is right.
- [ ] Two short transfers: `received_amount` is the total. `CLOSE` and then another short transfer: reopened, and only the new one counts.
- [ ] A short transfer and then a full one: the order is `SUCCESS`, and the short one is listed as `ALREADY_PAID`.
- [ ] SePay then VNPay, VNPay then SePay, and SePay twice for one order: one enrollment, and the later money is listed as `ALREADY_PAID`. A repeated IPN does not add a second row.
- [ ] Paid with SePay after getting a VNPay link: reconciliation still asks VNPay, and "no such transaction" does not change the order.
- [ ] A failed step is retried and succeeds. If it keeps failing, it is listed with `PROCESSING_FAILED`.

#### Admins and the order status

- [ ] `ASSIGN` with the right amount, a wrong amount, to a paid order and to an unknown order follows rules 69 and 70.
- [ ] `ASSIGN` and `CLOSE` store the id of the admin.
- [ ] `CLOSE` removes the transaction from the list. Handling it again returns `transaction_not_found`.
- [ ] Each case of rule 71 returns `bad_request`.
- [ ] Students and instructors get `unauthorized` from the admin APIs. Anonymous callers get `unauthenticated`.
- [ ] The status API is right for all 3 statuses. Someone else's order returns `order_not_found`.

#### General

- [ ] Rules 76 to 79 hold when the requests run at the same time on PostgreSQL.
- [ ] The existing VNPay tests still pass.
- [ ] The logs do not contain the API key.
- [ ] A real or simulated transaction from SePay reached the webhook.
- [ ] `.env.example` has all the new environment variables.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

### Part H: Impact on existing work

- **The website** needs a page to choose how to pay, and a QR page with a countdown. It has to hide the QR code when the time is up, because the code still accepts transfers after the order expired.
- **Cancelling on VNPay's page makes the order fail,** as today. To switch to SePay then, the student has to order again, so the website should offer the choice first.
- **Admins** get another list to check regularly. Every payment into the account without a code appears there, so an account used only for course payments is best.
- **The server** needs an HTTPS domain that SePay can reach.

### Part H: Settled questions

thuan approved part H with all 3 suggestions.

1. **Does SePay run next to VNPay?** Yes, the student chooses one.
2. **Does an admin decide when too little or too much is transferred?** Yes, for both (rule 62). The QR code fills in the amount, so this should be rare.
3. **Is a webhook that is lost for good handled by hand in the MVP?** Yes. SePay repeats it for about 33 minutes, and after that the admin clicks Replay on SePay's website. A job that checks through SePay's API can come later.

### Part H: Known risks, not covered

- **An API key does not prove that the content was not changed,** and anyone with the key can create fake transactions. SePay recommends HMAC-SHA256 for production. It can be changed later without affecting the rest.
- **If the server is down for more than about 33 minutes,** webhooks no longer arrive by themselves. The student has paid, but the order still expires, until the admin clicks Replay.
- **`ACCEPT` without the full amount** still counts the full order price as revenue.
- **VNPay's code 07 or 04 for an order paid with SePay** is not listed anywhere, because it is not certain that there is money.
- **The QR image depends on `vietqr.app`.** If that site fails, the student can still transfer with the details shown next to it.
- **A bank that changes or cuts the content** loses the code. The transaction is listed as `NO_CODE`, and is not lost.
