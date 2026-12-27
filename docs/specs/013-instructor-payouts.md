# 013: Instructor payouts (MVP)

**Status:** Approved on 2026-12-27. The choices are listed under "Settled questions".
**Modules:** `order`, `identity`, `common` (settings and security)
**Builds on:** specs 011 and 012, which are on `dev` (PR #146). This spec uses their `final_price` and UUID order ids.
**Related:** "Rule 004-8" means rule 8 of `docs/specs/004-no-double-payment.md`.

The system calculates how much each instructor has to be paid. An admin transfers the money outside the system, then marks it as paid.

| API | Endpoint | Who | Change |
|---|---|---|---|
| View and change the share | `GET`, `PUT /api/v1/admin/settings/revenue-share` | Admins | **New** |
| List what is due | `GET /api/v1/admin/payouts/due?month=2027-01` | Admins | **New** |
| Mark as paid | `POST /api/v1/admin/payouts` | Admins | **New** |
| Payout history | `GET /api/v1/admin/payouts` | Admins | **New** |
| Bank account | `GET`, `PUT /api/v1/payouts/account` | Instructors | **New** |
| Unpaid amount | `GET /api/v1/payouts/balance` | Instructors | **New** |
| Earnings per sold course | `GET /api/v1/payouts/earnings` | Instructors | **New** |
| Received payouts | `GET /api/v1/payouts` | Instructors | **New** |

## Context

- The system only has revenue statistics for instructors. It has no share, no amount owed, no bank account and no payout history (from the code).
- The statistics cannot be used for payouts. Spec 011 changes them to the amounts really paid, but they still count a course that a student paid for twice and has to be refunded for.
- The statistics are also recalculated on every view, so they cannot tell what was already paid.

## Decisions

- Instructors get 50%.
- Payouts happen once a month.
- There is no minimum amount.

## Terms

- **Earning:** the money an instructor gets from one course in one order. Each sold course is one earning.
- **Payout:** one transfer from an admin to one instructor, for one or more earnings.
- **Finished month:** a month before the current one, in Vietnam time.

## Do

- Record the instructor's share as soon as an order succeeds.
- Tell admins whom to pay, how much and to which account.
- Make sure that no earning is paid twice or forgotten.
- Let instructors see what is unpaid and what they received.

## Don't

- Don't transfer money automatically, and don't call a bank's API or SePay.
- Don't let instructors request a payout.
- Don't add a share per instructor, course or coupon.
- Don't split one course between several instructors.
- Don't calculate or withhold tax.
- Don't pay a part. Every payout covers all unpaid earnings up to the end of the chosen month.
- Don't change the statistics APIs. They still show the revenue before the split.
- Don't send emails or notifications.
- Don't add dependencies to `pom.xml`.
- Don't update `docs/main-flows.md` or `docs/system-design`.

## Rules

### A. Share

1. The instructor's share is `instructor_percent`, a whole number from 0 to 100, 50 by default. It is the same for all instructors.
2. Admins view and change it through the settings API, following the general rules of spec 008 (rules 008-1 to 008-7).
3. A new share only applies to orders that succeed afterwards. Recorded earnings do not change.

### B. Recording earnings

4. When an order becomes `SUCCESS`, each course that the student just got creates an earning for the instructor who owns it. This happens in the same transaction as the change of the order status.
5. The amount is `final_price × share / 100`, rounded down to whole đồng. The earning stores the `final_price`, share, amount and instructor of that moment.
6. A course that the student already had, which is the part to refund under rule 004-10, creates no earning.
7. An earning of 0đ is not recorded, for example for a free course or a 100% discount.
8. A course owned by an admin creates no earning. All of its money belongs to the platform.
9. An earning belongs to the month in which the order became `SUCCESS`, in Vietnam time. Money that arrives late, or that an admin accepts later, counts in the month when it is recorded. So a finished month never gets new earnings.
10. An event that is delivered again does not create a second earning.
11. If the course is later taken down or gets a new price, or the instructor is deactivated, existing earnings do not change.

### C. Bank account

12. Instructors save a bank name, an account number and an account name. All three are required. The account number has 6 to 30 characters, only letters without accents and digits. The other two have at most 100 characters. Otherwise the response is `bad_request`.
13. To save, the instructor must send `current_password`. If it is wrong, the response is `current_password_incorrect` and nothing changes. The attempt limit is shared with the staff password and email changes (rules 006-5 and 006-6).
14. If nothing was saved yet, `GET` returns null in `data`.
15. Only the instructor can view and change their own account through this API. Admins only see it in the due list and the history, and cannot change it.

### D. Paying instructors

16. `GET /admin/payouts/due` takes a `month` as `yyyy-MM`, which must be a finished month. A missing or malformed month, the current month and a future month return `bad_request`.
17. Each row is an instructor with unpaid earnings up to the end of that month, **including earlier unpaid months**. It has the id, name, email, total amount, number of earnings and bank account. The list is sorted by instructor id, with pages like the refund list.
18. An instructor without a bank account is still listed, with a null account. A deactivated instructor is listed too, and so is a user whose role is no longer instructor. They can be paid like the others: only the recorded earnings count, not the current role.
19. After the transfer, the admin calls `POST /admin/payouts` with `instructor_id`, `month`, `amount` and `reference` (the bank's transaction number, 1 to 100 characters, not blank). A missing or invalid field returns `bad_request`.
20. The payout covers all unpaid earnings up to the end of that month. `amount` must be exactly their total. Otherwise the response is `payout_amount_changed` and nothing is saved.
21. If nothing is unpaid, the response is `payout_nothing_to_pay`. If the instructor has no bank account, it is `payout_account_missing`. If the instructor does not exist, it is `user_not_found`.
22. A payout stores the amount, month, reference, time, the admin who marked it and a copy of the bank account. If the instructor changes the account later, the history does not change.
23. A saved payout cannot be changed or deleted through the API.
24. `GET /admin/payouts` returns all payouts, newest first, with pages.

### E. What instructors see

25. `GET /payouts/balance` returns `unpaid_amount`, the total of all unpaid earnings, and `payable_amount`, the part from finished months.
26. `GET /payouts/earnings` returns each earning: course title, `final_price`, share, amount, date, and whether it was paid. Newest first, with pages. It returns no student data and no order id.
27. `GET /payouts` returns the received payouts: amount, month, reference, payment date and account number. Newest first, with pages.
28. Instructors only see their own data. Students and admins get `unauthorized` from the APIs of parts C and E. Callers who are not logged in get `unauthenticated`.

### Concurrent requests

29. Two admins mark the same instructor as paid at once: one succeeds, the other gets `payout_nothing_to_pay` or `payout_amount_changed`. Each earning is in only one payout.
30. An order succeeds while an admin marks a payout: the new earning belongs to the current month, so it does not affect the payout.
31. An admin changes the share at the moment an order succeeds: the earning uses the old or the new share, and stores the one it used.
32. None of these cases returns `internal_error`.

## Error codes

There are 3 new codes, all with the `status` `"400"`:

| Code | `message` |
|---|---|
| `payout_amount_changed` | `The amount to pay is now 588200` |
| `payout_nothing_to_pay` | `Instructor 5 has nothing to be paid` |
| `payout_account_missing` | `Instructor 5 has no bank account` |

## Data

| Table | Content |
|---|---|
| `instructor_earning` | Earnings. `order_detail_id` is unique, so a course in an order is recorded only once. `payout_id` is null until it is paid |
| `payout` | Payouts, with a copy of the bank account |
| `payout_account` | Bank accounts, one row per instructor. Deleted together with the user |
| `setting` | New group `REVENUE_SHARE`. The script removes the check constraint on `key`, which only allows the two old groups |

**`docs/sql/add_instructor_payouts.sql`** creates the tables, lets `setting` accept the new group, and records the earnings of orders that already succeeded, at 50%. Run it **before** the deployment, and again **right after** it for the orders that succeeded in between.

```sql
BEGIN;

CREATE TABLE IF NOT EXISTS public.payout_account (
    instructor_id bigint PRIMARY KEY REFERENCES public."user" (id) ON DELETE CASCADE,
    bank_name varchar(100) NOT NULL,
    account_number varchar(30) NOT NULL,
    account_name varchar(100) NOT NULL,
    updated_at timestamp(6) NOT NULL
);

CREATE TABLE IF NOT EXISTS public.payout (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    instructor_id bigint NOT NULL REFERENCES public."user" (id),
    month date NOT NULL,
    amount bigint NOT NULL CHECK (amount > 0),
    reference varchar(100) NOT NULL,
    bank_name varchar(100) NOT NULL,
    account_number varchar(30) NOT NULL,
    account_name varchar(100) NOT NULL,
    paid_at timestamp(6) NOT NULL,
    paid_by bigint NOT NULL
);

CREATE TABLE IF NOT EXISTS public.instructor_earning (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    instructor_id bigint NOT NULL REFERENCES public."user" (id),
    order_detail_id bigint NOT NULL REFERENCES public.order_detail (id),
    final_price bigint NOT NULL,
    percent integer NOT NULL CHECK (percent BETWEEN 0 AND 100),
    amount bigint NOT NULL CHECK (amount > 0),
    earned_at timestamp(6) NOT NULL,
    payout_id bigint REFERENCES public.payout (id),
    CONSTRAINT uk_instructor_earning_order_detail UNIQUE (order_detail_id)
);

CREATE INDEX IF NOT EXISTS idx_instructor_earning_unpaid
    ON public.instructor_earning (instructor_id, earned_at) WHERE payout_id IS NULL;

-- Hibernate created this check with only the groups of spec 008, and does not update it when a group is added.
ALTER TABLE public.setting DROP CONSTRAINT IF EXISTS setting_key_check;

-- Orders with a refund are left out, because it is not stored which of their courses was refunded.
INSERT INTO public.instructor_earning (instructor_id, order_detail_id, final_price, percent, amount, earned_at)
SELECT u.id, od.id, od.final_price, 50, od.final_price * 50 / 100, p.pay_date
FROM public.order_detail od
JOIN public.orders o ON o.id = od.order_id
JOIN public.payment p ON p.order_id = o.id
JOIN public.course c ON c.id = od.course_id
JOIN public."user" u ON u.id = c.user_id
WHERE o.status = 'SUCCESS' AND p.status = 'COMPLETED' AND p.refund_amount IS NULL
  AND p.pay_date IS NOT NULL AND u.role = 'ROLE_INSTRUCTOR' AND od.final_price * 50 / 100 > 0
ON CONFLICT (order_detail_id) DO NOTHING;

COMMIT;
```

Then find the orders with a partial refund, and add their earnings by hand if there are any:

```sql
SELECT o.id, p.amount, p.refund_amount
FROM public.orders o
JOIN public.payment p ON p.order_id = o.id
WHERE o.status = 'SUCCESS' AND p.refund_amount < p.amount
  AND NOT EXISTS (SELECT 1 FROM public.instructor_earning e
                  JOIN public.order_detail od ON od.id = e.order_detail_id WHERE od.order_id = o.id);
```

The script was run twice on PostgreSQL 16 with reduced tables: only courses of instructors in successful orders were recorded, the amounts were rounded correctly, the order with a refund appeared in the second query, and the second run created no duplicates.

The `setting` constraint and `ON DELETE CASCADE` were added later and tried separately on PostgreSQL 16. With the old constraint, saving `REVENUE_SHARE` fails. Without it, saving works.

## Example

Course 1 is sold for 126,000đ and course 2 for 270,000đ, both from one instructor, with a share of 50%: the two earnings are 63,000đ and 135,000đ, 198,000đ in total.

`PUT /api/v1/admin/settings/revenue-share`:

```json
{ "instructor_percent": 50 }
```

`PUT /api/v1/payouts/account`:

```json
{
  "bank_name": "TPBank",
  "account_number": "0123499999",
  "account_name": "NGUYEN VAN A",
  "current_password": "********"
}
```

`GET /api/v1/admin/payouts/due?month=2027-01`, one row:

```json
{
  "instructor_id": 5,
  "full_name": "Nguyen Van A",
  "email": "instructor@example.com",
  "amount": 198000,
  "earning_count": 2,
  "account": {
    "bank_name": "TPBank",
    "account_number": "0123499999",
    "account_name": "NGUYEN VAN A"
  }
}
```

`POST /api/v1/admin/payouts`:

```json
{ "instructor_id": 5, "month": "2027-01", "amount": 198000, "reference": "FT27032000001" }
```

`GET /api/v1/payouts/balance`:

```json
{ "unpaid_amount": 250000, "payable_amount": 198000 }
```

## Notes for planning

- **Where the code goes:** the `order` module, which can already read orders, courses and users. No new module is needed.
- **Rule 2:** add `REVENUE_SHARE` to `SettingGroup`, and use `SettingStore` like `SecuritySettingsService`. Tests with a new database do not find the old check constraint on `setting.key`, because Hibernate creates it there with all groups.
- **Rules 4, 6 and 10:** `PaymentCompletedEventListener.complete` already calculates `newDetails`, the courses the student did not have. Record the earnings there, when the order status changes to `SUCCESS`. 0đ orders also pass through it, and rule 7 leaves them out.
- **Rule 9:** `earned_at` is the time of recording, from `VietnamClock`, not `payDate`.
- **Rule 13:** `StaffCredentialService.lockWithPassword` is `private`. `identity` needs a method that checks the password of the logged-in staff user, sharing `StaffAccountService` and the `staff-credentials` limit.
- **Rules 20 and 29:** lock the unpaid earnings with `PESSIMISTIC_WRITE`, ordered by id, before adding them up and comparing with `amount`.
- **Rule 28:** add `/api/v1/payouts/**` for `ROLE_INSTRUCTOR` in `SecurityFilterChainConfig`. `/api/v1/admin/**` is already for admins only.
- **Deleting users:** an instructor with earnings also has courses, so the foreign key of `course` already blocks the deletion, as today. An instructor with only a bank account can still be deleted, because of `ON DELETE CASCADE`. If the entity maps the user as an association, it needs `@OnDelete(action = OnDeleteAction.CASCADE)`, so that tables created by Hibernate behave the same. This spec does not change that API.

## Done when

### A and B. Share and earnings

- [ ] Without a saved setting, the share is 50. The values -1, 101, a decimal number and null return `bad_request`.
- [ ] The example above gives exactly 63,000 and 135,000. A `final_price` of 99,999 gives 49,999.
- [ ] Changing the share does not change old earnings. The next order uses the new share.
- [ ] An order with an owned course and a new one: only the new one creates an earning.
- [ ] Unpaid orders, failed orders and orders under review create no earning. An order that an admin accepts with `ACCEPT` does.
- [ ] 0đ orders, free courses and courses of admins create no earning.
- [ ] A repeated event, one after another and at once, creates only one earning per course.
- [ ] When recording an earning fails, the order is not `SUCCESS` yet, and the step is retried.
- [ ] An order that succeeds at 00:30 on the 1st in Vietnam time belongs to the new month, even if the JVM runs in UTC.

### C. Bank account

- [ ] Saving and changing work with the right password. A wrong password changes nothing. Too many attempts return `too_many_requests`.
- [ ] Each missing, blank or malformed field returns `bad_request`.
- [ ] An instructor with a bank account but no courses can be deleted, and the account is deleted too.
- [ ] Other instructors, admins and students cannot view it through this API.
- [ ] The logs contain no account number and no password.

### D. Paying instructors

- [ ] The list has the right totals, including earlier unpaid months and without the current month.
- [ ] The current month, a future month, a missing month and a malformed month return `bad_request`.
- [ ] After marking as paid, the instructor leaves the list, all earnings have a `payout_id`, and the history is complete.
- [ ] An `amount` that is 1đ off, nothing to pay, a missing account and an unknown instructor return the right errors, and nothing is saved.
- [ ] The instructor changes the account after being paid: the history still shows the old one.
- [ ] A deactivated instructor, and one who became an admin, are listed and can be marked as paid if they have a bank account.
- [ ] A list of 1 and of 10 instructors uses the same number of SQL statements.

### E. What instructors see

- [ ] `unpaid_amount` and `payable_amount` are right with earnings from this month, from last month and already paid.
- [ ] The earnings and payouts only contain the instructor's own data, and no student data.
- [ ] The permissions follow rule 28.

### General

- [ ] Rules 29 to 32 hold when the requests run at the same time on PostgreSQL.
- [ ] Running the script twice creates no duplicate earnings.
- [ ] After the script, the share can be saved in a database whose `setting` table has the old check constraint.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **The admin website** needs a page for what is due per month, a payout history and a field for the share.
- **The instructor website** needs a page for the bank account and one for the money.
- **Two different numbers:** the statistics show the revenue before the split, and the money page shows the instructor's part. The website should say so clearly to avoid confusion.
- **Instructors** have to enter their bank account first. Without it, an admin cannot mark a payout.
- **Deactivated instructors without a bank account** cannot log in to enter one. An admin reactivates them, they save the account, and the admin can deactivate them again.
- **Before an instructor becomes an admin,** they should save their bank account, because admins cannot use the instructor pages. Otherwise their role has to be changed back for a short time.

## Settled questions

thuan approved the spec with the suggestions of questions 1 to 4. Questions 5 to 7 came up when the spec was checked against the code, and were settled on 2026-12-27.

1. **Does changing the bank account require the current password?** Yes (rule 13). Otherwise, someone who takes over an instructor's session could send the money to another account.
2. **Does all money of courses owned by an admin belong to the platform?** Yes (rule 8).
3. **How is a payout corrected that was marked by mistake?** The MVP has no undo, and it is corrected in the database. The API requires the exact amount and a transaction number, so mistakes are unlikely.
4. **Do orders that succeeded before this feature also count at 50%?** Yes, through the script above. Orders from before part G of spec 012 were deleted, so they cannot be counted.
5. **How is a deactivated instructor without a bank account paid?** An admin reactivates them for a short time, so they can save it. Admins still cannot enter an account (rule 15).
6. **What happens to unpaid earnings when an instructor becomes an admin?** They stay in the due list and can be paid (rule 18). New sales belong to the platform (rule 8).
7. **Can an instructor with a saved bank account be deleted?** Yes, if they have no courses, as today. The account is deleted too.

## Known risks, not covered

- **Refunds outside the system:** if an admin pays back a student for a normal purchase, for example after a complaint, the instructor's earning is not reduced.
- **Tax:** the system withholds nothing and creates no documents. Ask an accountant before paying real money.
- **The system does not check that a bank account is real,** and does not know whether the admin made the transfer.
- **If the instructor changes the account between the transfer and the marking,** the history stores the new account, although the money went to the old one.
- **The fees of VNPay, SePay and the bank** are paid by the platform, because the share is based on what the student paid.
