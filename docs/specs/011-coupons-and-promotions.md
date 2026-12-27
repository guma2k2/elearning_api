# 011: Coupons and promotions (MVP)

**Status:** Approved on 2026-12-27. Implemented. The choices are listed under "Settled questions". Checked against the code later that day, which changed rules 12, 17, 19, 21, 22 and 38, the checks before the script and the known risks.
**Modules:** `order`, `payment`, `course`
**Related:** "Rule 004-8" means rule 8 of `docs/specs/004-no-double-payment.md`. Spec 010 is already implemented.

The spec has three parts:

- **A. Prices and orders:** how prices are calculated, the amounts stored in an order, 0đ orders, expiring orders, revenue.
- **B. Coupons:** validation and use limits.
- **C. Promotions:** applying them to prices, preventing overlaps, fixing deletion.

| API | Endpoint | Who | Change |
|---|---|---|---|
| APIs that return courses with `discounted_price` | Search, by category, best sellers, details, cart, my courses | As today | `discounted_price` is the price after the promotion |
| Place an order | `POST /api/v1/orders` | Student | Applies the promotion, then the coupon. Checks coupon uses. A 0đ order completes at once |
| Get a payment link | `POST /api/v1/payments/vn-pay` | Student | Refuses an expired order |
| View orders | `GET /api/v1/orders/user`, `/orders/user/status/{status}`, `/admin/orders/paging` | As today | Adds `final_price` for each course. `total_price` never changes later |
| Check a coupon | `GET /api/v1/coupons/code/{code}` | Everyone | Ignores case. Reports when no uses are left |
| Manage coupons | `/api/v1/admin/coupons` | Admin | Adds `max_uses` and `used_count`. Validates data |
| Manage promotions | `/api/v1/admin/promotions` | Admin | Validates data and overlaps. Deletion works |
| Courses to assign to a promotion | `GET /api/v1/admin/courses/promotions/{promotionId}` | Admin | Correct courses and correct `assigned` |
| Instructor revenue | `GET /api/v1/statistic/time`, `/statistic/course` | As today | Based on what students actually paid |

## Context

The problems below were reproduced with PostgreSQL on `dev`, except those marked "from the code".

- **Promotions do not lower any price.** A 200,000đ course in a 50% promotion is still shown and sold at 200,000đ.
- **Discounts have no limits.** A 150% coupon creates a payment of -100,000đ, and a -50% coupon raises the price.
- **A 0đ order cannot be completed,** because only VNPay can make an order succeed.
- **Editing a coupon changes the total of old orders,** because the total is recalculated on every read.
- **Instructor revenue uses the original price,** not what the student paid. The yearly statistic also counts unpaid orders (from the code).
- **Unpaid orders never expire,** so they keep a discount forever (from the code).
- **Coupons have no use limit** (from the code).
- **A course can still be in two promotions at the same time,** after a date change or when two requests run at once.
- **Promotions cannot be deleted.** The API always returns `internal_error`.
- **Times depend on the server's time zone.** The list of courses to assign to a promotion is 7 hours off. If the server runs in UTC, the times sent to VNPay are also in UTC, although the code means to send Vietnam time.

## Decisions

- The MVP covers both coupons and promotions.
- A course on promotion can also take a coupon. The promotion comes off first, and the coupon applies to the remaining price.
- Each student can use a coupon at most once.
- Unpaid orders expire after 15 minutes.
- Instructor revenue is what students actually paid.
- Discounts can be up to 100%. A 0đ order completes at once, without VNPay.
- Course APIs do not return the discount percentage or the end time of a promotion.

## Terms

- **Original price:** the course's `price`. A free course has price 0.
- **Promotion price:** the original price minus the running promotion. Without a promotion, it equals the original price.
- **Final price (`final_price`):** the amount to pay for one course in an order, after the promotion and the coupon.
- **Running:** from `start_time` until just before `end_time`.
- **Coupon use:** an order with the coupon and status `SUCCESS` or `PENDING`.

## Do

- Apply promotions to displayed prices and order prices.
- Store the final price of each course in the order, and use it for totals, refunds and instructor revenue.
- Limit coupon uses.
- Complete 0đ orders at once, and let unpaid orders expire.
- Validate coupon and promotion data, and return clear errors.
- Use Vietnam time for coupons, promotions, order expiry and VNPay.

## Don't

- Don't add fixed-amount discounts, a maximum discount or a minimum order value.
- Don't add coupons for specific courses, categories, instructors or students.
- Don't let instructors create coupons or promotions.
- Don't allow more than one coupon per order.
- Don't add the discount percentage or the promotion's end time to course APIs.
- Don't add tables, and don't store a discounted price in `course`.
- Don't add order or payment statuses.
- Don't call VNPay's refund API.
- Don't fix the division by 100 in `GET /statistic/time`. Clients multiply it back, as documented.
- Don't add dependencies to `pom.xml`.

## Rules

### A. Prices and orders

**Calculation**

1. Promotion price = original price minus `original price × percent / 100`. Final price = promotion price minus `promotion price × coupon percent / 100`. Each discount is rounded down to a whole đồng. Every course is calculated separately.
2. The amount to pay for an order is exactly the sum of its `final_price` values.
3. Prices and percentages are read from the database when the order is placed. The server accepts no price from the client.

**Display**

4. `price` is the original price, and `discounted_price` is the promotion price. Coupons do not affect either.
5. Without a running promotion, `discounted_price` equals `price`. For a free course, `discounted_price` is always 0. Course responses get no new fields.
6. Course details, the cart and orders are always up to date. Search, by category and best sellers can be up to 5 minutes late when a promotion starts or ends by itself, because they are cached. When an admin edits a promotion, or adds or removes a course, these lists are correct at once.
7. The staff course list does not change.

**Stored in the order**

8. Each course in an order stores `price` (original) and `final_price` as they were when the order was placed. `total_price` is the sum of `final_price`. Later changes to the coupon, promotion or course price change none of these.
9. The amount to refund (rule 004-10) is split by `final_price`, not by `price`.
10. Instructor revenue, and the admin's revenue by course, is the sum of `final_price` over `SUCCESS` orders. Unpaid and failed orders are not counted, including in the yearly view.

**Placing an order**

11. `order_details` needs at least one course, and each needs a `course_id`. Otherwise the request returns `bad_request`. This matters because an empty order is also a 0đ order.
12. An order with a total of 0đ completes at once, without VNPay: a 0đ payment is `COMPLETED`, the order becomes `SUCCESS` and the student is enrolled. This covers 100% coupons, 100% promotions and free courses. Enrollment runs right after the order is placed, and is retried if it fails, like after a VNPay payment today. `POST /orders` still returns only the order id. The website decides whether to skip VNPay from the `total_price` of the saved order in `GET /orders/user`, not from its own total.
13. An order refused for any reason saves nothing, cancels no old order, takes no coupon use and leaves the cart unchanged.

**Order expiry**

14. An unpaid order expires 15 minutes after it was placed. Until then its price is kept, even if the coupon or promotion has ended.
15. Asking for a payment link for an expired order returns `order_expired`. The VNPay link expires together with the order, not 15 minutes after the link was requested.
16. Within about 1 minute after expiry, the order becomes `FAILURE` with the reason `Expired`, its payment becomes `FAILED`, and the coupon use is released.
17. If money still arrives after the order expired, the order succeeds under rules 004-8 and 004-9, at the stored price. The coupon use counts again, even beyond `max_uses`. The same goes for an order that was replaced (rule 22), even if the student has used the coupon in another order since.

### B. Coupons

18. `code` ignores case. The server trims it and stores it in upper case, so `sale20` and `SALE20` are the same code.
19. A coupon that is running, has uses left and was not used by this student applies to every course in the order. If the promotion prices already add up to 0đ, the coupon is checked as usual but not stored: the order shows `No coupon`, takes no use, and replaces no order because of the coupon.
20. `max_uses` is the total number of uses by all students. Null means no limit. When none are left, the request returns `coupon_used_up`.
21. Each student can use a coupon at most once. Once an order with it is paid, a second use returns `coupon_already_used`. An unpaid order does not block the student (rule 22). If the coupon also has no uses left, `coupon_already_used` is returned, not `coupon_used_up`.
22. A `PENDING` order holds one use until it succeeds, fails, is replaced or expires. A new order replaces the student's unpaid orders that share a course with it (rule 004-3), and also those that hold the same coupon, even for other courses. They are cancelled in the same way, with the same reason. Orders about to be replaced are not counted, so a student can always order again with the same coupon.
23. A refunded order still counts as a use.
24. `GET /coupons/code/{code}` returns `coupon_used_up` when no uses are left. It does not check the individual student, and does not return `max_uses` or `used_count`. The result is only a preview: `POST /orders` decides.
25. The admin APIs also return `max_uses` and `used_count`. `max_uses` may be set below the number of uses so far: then nobody else can use the coupon, and old orders do not change.
26. A coupon with orders cannot be deleted (`coupon_has_orders`), as today. To stop it, change `end_time`. If a student orders with a coupon while an admin deletes it, either the order succeeds and the deletion returns `coupon_has_orders`, or the deletion succeeds and the order returns `coupon_not_found`.

### C. Promotions

27. A running promotion lowers the price of every course assigned to it.
28. A course cannot be in two promotions that overlap in time. This is checked when a course is added and when a promotion's dates change. An overlap returns `promotion_conflict` and saves nothing. A promotion that ends exactly when another starts does not overlap it.
29. If old data has a course in two running promotions, the higher percentage applies.
30. A promotion can only be deleted when it has no courses (`promotion_has_courses`). An unknown promotion returns `promotion_not_found`.
31. The list of courses to assign contains the courses in this promotion (`assigned` is `true`), and the courses that are in no promotion overlapping it (`assigned` is `false`). An unknown promotion returns `promotion_not_found`.
32. Deleting a course that is in a promotion returns `course_in_promotion` instead of `internal_error`. An admin removes the course from the promotion first.

### General

33. Invalid data returns `bad_request` and saves nothing, on create and on update:

| Field | Condition |
|---|---|
| Coupon `code` | 1 to 50 characters: unaccented letters, digits, `-` and `_` only |
| Promotion `name` | Not blank, at most 255 characters |
| `discount_percent` | Integer from 1 to 100, required |
| `max_uses` | Null, or at least 1 |
| `start_time`, `end_time` | Required, format `yyyy-MM-dd HH:mm:ss` |

34. `end_time` must be after `start_time`. Otherwise the request returns `coupon_invalid_date_range` or `promotion_invalid_date_range`, also on update.
35. All coupon, promotion and order expiry times are Vietnam time. The results are the same whatever the server's time zone. The same goes for the times sent to VNPay.
36. The admin's coupon and promotion lists show the newest first.

**Concurrent requests**

37. Several students use the last use of a coupon at once: exactly one order succeeds, the others get `coupon_used_up`.
38. One student sends two orders for different courses with the same coupon at once: both succeed, but the later one replaces the earlier one. Only one stays payable, and the coupon has one use.
39. Two requests at once would put a course in two overlapping promotions, by adding the course or changing dates: one succeeds, the other gets `promotion_conflict`.
40. Two requests at once create a coupon with the same code: one succeeds, the other gets `coupon_code_duplicated`.
41. Money arrives exactly when the order expires: the order always ends as `SUCCESS`, and the student is enrolled.

## Error codes

Errors keep the project's format: HTTP 200, the status code in `status` and the error code in `data`. There are 4 new codes, all with `status` `"400"`:

| Code | `message` |
|---|---|
| `coupon_used_up` | `Coupon SALE20 has no uses left` |
| `coupon_already_used` | `You have already used coupon SALE20` |
| `order_expired` | `Order 5 has expired` |
| `course_in_promotion` | `Course 5 is in a promotion and cannot be deleted` |

## Data

| Table | Change |
|---|---|
| `order_detail` | Add `final_price bigint` |
| `payment` | Add `expires_at timestamp`, null when nothing has to be paid |
| `coupon` | Add `max_uses integer null`. Constraint `ck_coupon_discount_percent` |
| `promotion` | Constraint `ck_promotion_discount_percent` |

`expires_at` is in `payment`, not in `orders`, because the VNPay link is created in the `payment` module, which must not read `orders`. `orders`, `course` and `course_promotion` do not change.

The script `docs/sql/add_final_prices.sql` is needed. Run it **before** deploying, and again **right after** deploying, to fill in the orders created in between.

Before that, check the data with these 4 queries. All of them must return 0 rows. If not, fix the rows by hand first. For the first 3, the script would stop and change nothing. For the last one, it would run but leave those orders `PENDING` forever:

```sql
SELECT id, code, discount_percent FROM public.coupon WHERE discount_percent NOT BETWEEN 1 AND 100;
SELECT id, name, discount_percent FROM public.promotion WHERE discount_percent NOT BETWEEN 1 AND 100;
SELECT upper(trim(code)), count(*) FROM public.coupon GROUP BY 1 HAVING count(*) > 1;
SELECT o.id AS order_id, o.coupon_id, p.id AS payment_id, p.amount, p.bank_tran_no
FROM public.orders o JOIN public.payment p ON p.order_id = o.id
WHERE o.status = 'PENDING' AND p.status IS NULL ORDER BY o.id;
```

The last query finds unpaid orders with a payment from the old payment flow, which stored no status. Their bank transaction number suggests that the student paid, so an admin checks each one with VNPay. If it was paid, set the order to `SUCCESS` and the payment to `COMPLETED`, and enroll the student. If not, set them to `FAILURE` and `FAILED`. `elearning_data.sql` has 8 such orders.

**`add_final_prices.sql`**

```sql
BEGIN;

ALTER TABLE public.order_detail ADD COLUMN IF NOT EXISTS final_price bigint;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS expires_at timestamp(6);
ALTER TABLE public.coupon ADD COLUMN IF NOT EXISTS max_uses integer;

-- Payments without txn_ref are from the old payment flow, which stored the amount times 100.
WITH paid AS (
    SELECT DISTINCT ON (order_id) order_id,
           CASE WHEN txn_ref IS NULL THEN amount / 100 ELSE amount END AS amount
    FROM public.payment
    ORDER BY order_id, id DESC
), line AS (
    SELECT id, order_id, coalesce(price, 0) AS price,
           sum(coalesce(price, 0)) OVER (PARTITION BY order_id ORDER BY id) AS running,
           sum(coalesce(price, 0)) OVER (PARTITION BY order_id) AS total
    FROM public.order_detail
)
UPDATE public.order_detail od
SET final_price = greatest(0, CASE
    WHEN line.total = 0 THEN 0
    WHEN paid.amount IS NOT NULL THEN
        floor(paid.amount * line.running / line.total)
        - floor(paid.amount * (line.running - line.price) / line.total)
    ELSE line.price - floor(line.price * coalesce(c.discount_percent, 0) / 100)
END)
FROM line
JOIN public.orders o ON o.id = line.order_id
LEFT JOIN paid ON paid.order_id = line.order_id
LEFT JOIN public.coupon c ON c.id = o.coupon_id
WHERE od.id = line.id AND od.final_price IS NULL;

UPDATE public.payment
SET expires_at = (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') + interval '15 minutes'
WHERE status = 'PENDING' AND expires_at IS NULL;

UPDATE public.orders o
SET status = 'FAILURE', reason_failed = 'Expired'
WHERE o.status = 'PENDING'
  AND NOT EXISTS (SELECT 1 FROM public.payment p WHERE p.order_id = o.id);

UPDATE public.coupon SET code = upper(trim(code)) WHERE code <> upper(trim(code));

ALTER TABLE public.coupon DROP CONSTRAINT IF EXISTS ck_coupon_discount_percent;
ALTER TABLE public.coupon ADD CONSTRAINT ck_coupon_discount_percent CHECK (discount_percent BETWEEN 1 AND 100);
ALTER TABLE public.promotion DROP CONSTRAINT IF EXISTS ck_promotion_discount_percent;
ALTER TABLE public.promotion ADD CONSTRAINT ck_promotion_discount_percent CHECK (discount_percent BETWEEN 1 AND 100);

COMMIT;
```

- **`final_price` of old orders comes from the amount in `payment`,** so it is right even when the coupon was edited. Orders without a payment use the coupon as it is now.
- **Old payments store the amount times 100.** Since commit `29d314b` (2026-12-23) they do not, and they have a `txn_ref`. The script uses `txn_ref` to tell them apart.
- **Old `PENDING` orders:** those that never had a payment become `FAILURE`. Those with a pending payment get 15 more minutes. Those with a payment without a status are not changed, and are fixed by hand before (see the last query above).
- **The script was tested** twice in a row on PostgreSQL 15, with `elearning_data.sql` and a few orders from the new payment flow. The sum of `final_price` matched the payment for every order, and the second run changed nothing.

## Example

Course 1 costs 200,000đ and is in a 30% promotion. Course 2 costs 300,000đ and has no promotion. Coupon `SALE10` takes off 10%.

| | Original price | After promotion | Final price |
|---|---|---|---|
| Course 1 | 200,000 | 140,000 | 126,000 |
| Course 2 | 300,000 | 300,000 | 270,000 |
| **Total** | 500,000 | 440,000 | **396,000** |

Course 1 in search results, with the other fields unchanged:

```json
{
  "id": 1,
  "price": 200000,
  "discounted_price": 140000
}
```

Part of the order:

```json
{
  "id": 25,
  "coupon": "SALE10",
  "status": "PENDING",
  "order_details": [
    { "id": 40, "price": 200000, "final_price": 126000 },
    { "id": 41, "price": 300000, "final_price": 270000 }
  ],
  "total_price": 396000
}
```

`POST /api/v1/admin/coupons`:

```json
{
  "code": "sale10",
  "discount_percent": 10,
  "max_uses": 100,
  "start_time": "2027-01-01 00:00:00",
  "end_time": "2027-02-01 00:00:00"
}
```

## Notes for planning

- **Rules 4 to 6:** the `course` module must not call `order`, which owns promotions. Do it like `ContentUseCheck`: declare an interface in `course/service` and implement it in `order`. It should take many ids at once, so that a list costs only one more SQL query. The limit of 6 queries in rule 010-10 becomes 7, so raise `MAX_SEARCH_STATEMENTS` in `CourseListTest`.
- **Rule 6:** the cache names of `course` are in `internal`, so `order` needs a method in `CourseService` to clear them. The best sellers cache is in `order`.
- **Rule 9:** `PaymentCompletedEventListener.shareOf` splits by `price`. When only one of the courses is on promotion, that refunds the wrong amount.
- **Rule 10:** change 3 queries in `OrderDetailRepository`. `findByYearAndEmail` lacks the `SUCCESS` condition.
- **Rule 12:** when the amount is 0, `PaymentService` stores a `COMPLETED` payment and publishes `PaymentCompletedEvent`. The steps after that, and their retries, already exist. Set `payDate`.
- **Rule 15:** check the expiry before the status, so that an expired order always returns `order_expired`, before and after the job runs. A `COMPLETED` payment still returns `payment_already_processed`.
- **Rule 16:** add a job in `order` that runs every minute, like `PurchaseEventRetry`. It asks `PaymentService` for the expired orders, then for each one locks the student, as `EarlierOrders` requires, and checks the status again. Use one transaction per order.
- **Rules 17 and 41:** the late payment flow of spec 004 already handles `FAILURE` orders. The test `latePaymentOfACancelledOrderGetsTheCourse` is a model.
- **Rules 20 to 22, 37 and 38:** lock the student first, as today, then the coupon row (`PESSIMISTIC_WRITE`), and only then count. Count from `orders`, without the orders about to be replaced. `EarlierOrders` finds orders by shared course only, so also look up the student's orders with the same coupon. Use `findPaid` on them too: an order that is paid but still `PENDING` counts as used and must not be replaced.
- **Rule 24:** use a separate record for admins, because the public API also uses `CouponVM`.
- **Rule 26:** remove `cascade` and `orphanRemoval` from `Coupon.orders`, because they can delete orders together with the coupon. Check with an `exists` query instead of loading every order. Lock the coupon row before the check, as an order does.
- **Rules 28 and 39:** checking before saving is not enough. Only admins change promotions, and rarely, so one advisory lock for all promotion changes is sufficient.
- **Rule 30:** the current bug is `@PathVariable("courseId")` where the path has `{promotionId}`.
- **Rule 35:** use `ZoneId.of("Asia/Ho_Chi_Minh")`. In `VNPayConfig`, `SimpleDateFormat` uses the server's time zone, although the `Calendar` has another one.
- **Rule 40:** the code already has a unique constraint. Convert the database error to `coupon_code_duplicated`.
- **The 1 to 100 constraints** must be declared on the entities, so that new databases have them too. `ddl-auto: update` may not add them to existing tables, so the script is still needed.

## Done when

### A. Prices and orders

- [x] The example above gives exactly 126,000, 270,000 and 396,000, in the order, in `payment` and in the VNPay link.
- [x] A price of 99,999đ with a 33% promotion and a 7% coupon gives a promotion price of 67,000 and a final price of 62,310.
- [x] A course in a running promotion has the right `discounted_price` in search, by category, best sellers, details, cart and my courses.
- [x] A promotion that has not started or has ended changes no price. At exactly `start_time` it applies, at exactly `end_time` it does not.
- [x] A free course in a promotion has `discounted_price` 0. Course responses have no new fields.
- [x] With the cache on, adding or removing a course and changing a promotion's percentage change the price in search at once.
- [x] Searching 1 course and 10 courses costs only one more SQL query for promotions.
- [x] Changing the coupon, promotion or course price after the order changes none of `price`, `final_price`, `total_price` and the payment amount.
- [x] An order with one owned and one new course, only one of them on promotion: the amount to refund is exactly the `final_price` of the owned course.
- [x] Revenue by month, year and course uses `final_price` and does not count `PENDING` or `FAILURE` orders.
- [x] `order_details` that is empty, null or lacks a `course_id` returns `bad_request`, and no order is saved.
- [x] An order with a 100% coupon becomes `SUCCESS`, and the student is enrolled without VNPay. Asking for a payment link for it returns `payment_already_processed`.
- [x] A 0đ order whose enrollment fails is retried and succeeds.
- [x] An order older than 15 minutes returns `order_expired` when a link is requested, before and after the job runs. After the job, the order is `FAILURE` with the reason `Expired`.
- [x] Requesting a link in minute 10 gives a `vnp_ExpireDate` 5 minutes later.
- [x] An order placed while the coupon was valid can still be paid at that price after the coupon ends, within the 15 minutes.
- [x] Money that arrives after the order expired: the order is `SUCCESS`, and the student is enrolled.

### B. Coupons

- [x] After creating `sale20`, both `SALE20` and `Sale20` work. Creating `SALE20` as well returns `coupon_code_duplicated`.
- [x] With `max_uses` 2, the third student gets `coupon_used_up`, from both the check and the order API. After one of the orders fails or expires, the third student can use it.
- [x] A student who bought with a coupon gets `coupon_already_used` the next time, also when the coupon has no uses left.
- [x] Ordering the same course again with the same coupon while the old order is unpaid succeeds, replaces the old order and counts as one use. This also holds when `max_uses` is 1.
- [x] Ordering another course with the same coupon while the old order is unpaid also succeeds and replaces the old order. If the old order is already paid, even if it is not `SUCCESS` yet, the request returns `coupon_already_used` and cancels nothing.
- [x] An order whose courses all cost 0đ, sent with a valid coupon, succeeds with `No coupon` and does not change `used_count`. The student can still use the coupon later. With an expired coupon it is refused.
- [x] Setting `max_uses` below `used_count` succeeds, and nobody else can use the coupon.
- [x] The public API has no `max_uses` or `used_count`. The admin APIs have them, with the right numbers.
- [x] An order refused because of its coupon cancels no old order and leaves the cart unchanged.
- [x] Deleting a used coupon returns `coupon_has_orders`, and the orders remain. Deleting an unused coupon succeeds. Deleting a coupon while a student orders with it ends as in rule 26, never with `internal_error`.

### C. Promotions

- [x] Adding a course to an overlapping promotion, and changing dates so that promotions overlap, both return `promotion_conflict` and change nothing. Back-to-back promotions are allowed.
- [x] Changing the name or percentage of a promotion with courses does not report a conflict with itself.
- [x] Deleting an empty promotion succeeds. With courses it returns `promotion_has_courses`, and an unknown one returns `promotion_not_found`.
- [x] The list of courses to assign follows rule 31, for a running and for a future promotion.
- [x] Deleting a course in a promotion returns `course_in_promotion`. After it is removed from the promotion, it can be deleted.

### General

- [x] Each condition in rules 33 and 34 has a test with a wrong value, for create and update. No request gets `internal_error`.
- [x] Instructors and students get `unauthorized` from the admin APIs. Anonymous callers get `unauthenticated`.
- [x] The time tests give the same results when the JVM runs in UTC and in Vietnam time. `vnp_CreateDate` is Vietnam time in both.
- [x] Rules 37 to 41 hold when the requests run at once on PostgreSQL. No request gets `internal_error`.
- [x] After the script, the sum of `final_price` of each old order matches its payment, and running it again changes nothing.
- [x] `docs/main-flows.md`, `docs/system-design/erd.md`, `docs/system-design/api-reference.md` and `docs/system-design/frontend-integration.md` match the changes above.
- [x] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **The website's checkout page** must calculate the total it shows with `discounted_price` and rule 1. After `POST /orders`, it finds the order in `GET /orders/user` and skips VNPay only if its `total_price` is 0.
- **The website** needs messages for `coupon_used_up`, `coupon_already_used` and `order_expired`.
- **The price can change between viewing and ordering,** if a promotion just started or ended. The price in the order is the right one.
- **Promotions already in the database start lowering prices** as soon as this is deployed. An admin should review them first.
- **Instructor revenue goes down** in months with coupons, and in the yearly view because unpaid orders are no longer counted.
- **Past coupon uses count,** so students who used a code before cannot use it again.
- **Coupons and promotions entered in another time zone than Vietnam's** will run at the wrong time. Until now they followed the server's time.

## Settled questions

thuan accepted the suggestions for questions 1, 2, 3 and 5, and chose "no" for question 4.

1. **Can each student use a coupon at most once?** Yes, for every coupon (rule 21).
2. **When does an unpaid order expire?** After 15 minutes (rule 14), the same as the VNPay link today.
3. **Does the instructor bear the discount?** Yes, revenue is what students actually paid (rule 10).
4. **Should course cards return the discount percentage and end time?** No. The website can still show the original price struck through next to the new one, from `price` and `discounted_price`.
5. **Are 100% discounts allowed?** Yes, for coupons and promotions (rules 12 and 33).

A check against the code on the same day raised 4 more questions. thuan accepted the suggestion for each:

6. **Does an unpaid order block its coupon for the same student?** No, a new order with the coupon replaces it (rules 21, 22 and 38).
7. **Does a coupon that saves nothing count as used?** No (rule 19).
8. **How does the website know the real total after ordering?** It reads the saved order (rule 12). `POST /orders` does not change.
9. **What happens to old unpaid orders with a payment that has no status?** An admin checks them by hand before the script runs.

## Known risks, not covered

- **Using a coupon twice on purpose:** a student can open the VNPay page of one order, place another order with the same coupon, and pay both. Both succeed at the stored price (rule 17), because the money has already been taken.
- **Orders with a very small total** may be refused by VNPay. No minimum was found in official documentation, so it has to be tried on the sandbox. Until now only very cheap courses had this risk, and now a 99% coupon has it too.
- **Guessing coupon codes:** the coupon check is public and has no rate limit. Short codes are easy to guess.
- **A person with several accounts** can still use a coupon several times. Only `max_uses` limits this.
- **Held uses:** many people who order without paying can hold all uses of a coupon for 15 minutes.
- **Renaming a used coupon** makes old orders show the new code. The amounts do not change.
- **An admin who sets an order to `SUCCESS` by hand** still does not enroll the student, as today.
- **An admin who sets a failed order back to `PENDING` by hand** leaves it unpaid forever: its payment stays `FAILED`, so it can neither be paid nor expire, and it holds its coupon use until the student orders with that coupon again or an admin sets it to `FAILURE`.
- **Revenue does not subtract refunds,** as in spec 004.
- **`GET /statistic/time` still divides totals by 100,** so clients still have to multiply. Old payments are stored times 100 and new ones are not, so the admin's totals mix two units. This should be fixed separately.
