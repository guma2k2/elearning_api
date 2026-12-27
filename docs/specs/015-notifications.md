# 015: Email and realtime notifications

**Status:** Approved by thuan on 2026-12-27. The choices are listed under "Settled questions". This is the main version. `015-notifications.vi.md` is the Vietnamese one.
**Modules:** `notification`, `discussion`, `course`, `order`, `payment`, `identity` (login sessions), `common` (WebSocket and settings)
**Related:** "Rule 008-3" means rule 3 of `docs/specs/008-system-settings.md`. This spec replaces the part about roles in rule 005-21, and the criterion "Updating a staff user's name or role ends no sessions" of spec 005: from now on, a role change ends the sessions of a staff user (rule 3).

The spec covers everything about notifications. It has 3 parts, done in 2 pull requests: part A first, then parts B and C together.

- **A. WebSocket security:** only logged-in people can connect, and they can only listen to channels they have access to. This comes first, because part B uses the same connection.
- **B. Notifications:** save them, show them in the bell, push them in realtime and send emails.
- **C. Settings:** admins turn each type of notification on or off. In the same pull request as part B.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Realtime connection | `/ws`, `/sockjs/ws` | Logged-in people | Needs a token to connect |
| Listen for new answers | `/topic/questions/{questionId}` | People with access to the course | Checks access. The server sends the messages |
| Send a message from the client | `/app/chat/{questionId}` | | **Removed** |
| Listen for your own notifications | `/user/queue/notifications` | Logged-in people | **New** |
| List of notifications | `GET /api/v1/notifications` | Logged-in people | **New** |
| Number of unread ones | `GET /api/v1/notifications/unread-count` | Logged-in people | **New** |
| Mark one as read | `PUT /api/v1/notifications/{id}/read` | Logged-in people | **New** |
| Mark all as read | `PUT /api/v1/notifications/read` | Logged-in people | **New** |
| View and change the notification settings | `GET`, `PUT /api/v1/admin/settings/notifications` | Admins | **New** |

## Context

The points below come from the code on `dev`.

- **The WebSocket channel needs no login.** Anyone can listen to the answers of a question, and the messages contain the email of the person who answered. Spec 003 recorded this risk and left it to a separate spec.
- **Anyone can send fake messages** under another person's name, through `/app/chat/{questionId}`. A client can also send straight to `/topic/questions/{questionId}`, so removing `MessageController` alone is not enough.
- **The server does not send new answers itself.** After saving, the client has to send the content to the channel again.
- **The only notifications today are 4 account emails:** verification code (registration and forgotten password), generated password, email change and MFA turned on.
- **A student and a staff user can share an email,** because the two kinds of account are in two tables. An email cannot decide who receives a notification.

## Decided

- Notifications are both by email and in realtime.
- "New question" is an important type, so it is included from the start.
- Everything about notifications is in one spec, and website changes are not included.
- Links in emails come from configuration variables, and open the home page until the website is ready.

## Terms

- **Account:** a student or a staff user. Student number 5 and staff user number 5 are different accounts.
- **Staff:** an instructor or admin, stored in the `user` table.
- **Notification type:** one of the 5 types in rule 12.
- **In-app notification:** a notification shown in the bell, and pushed in realtime if the recipient has the website open.
- **Course owner:** the staff user who created the course.
- **Active:** an account that an admin has not deactivated.

## Do

- Keep people who are not logged in, or have no access, out of the realtime channels.
- End the login sessions of a staff user when an admin changes their role.
- Let the server send a new answer itself after saving it.
- Save notifications and whether they were read, so people who did not have the website open still see them.
- Send 5 types of notifications by email and in the app.
- Let admins turn email and realtime on or off for each type.
- Update `docs/main-flows.md` and `docs/system-design`, because they would otherwise describe the old behaviour.

## Don't

- Don't let individual people turn off their own notifications. The settings apply to the whole system.
- Don't combine notifications into one email per day.
- Don't add push notifications on phones or in browsers, or SMS.
- Don't notify about certificates, new students, paid instructors or courses waiting for approval.
- Don't let anyone turn off the 4 existing account emails, and don't change how they are sent.
- Don't let admins edit the content of emails.
- Don't delete notifications, including old ones.
- Don't create notifications for events before the deployment.
- Don't move to Pusher, and don't support several backend instances.
- Don't add paging or content checks to Q&A, and don't remove emails from the Q&A APIs. Those belong to a separate spec.
- Don't include website changes. Those come later.
- Don't add dependencies to `pom.xml`.

## Rules

### A. WebSocket security

**Connecting**

1. The client sends its token in the header `Authorization: Bearer <token>` of the STOMP `CONNECT` command. The token is checked in the same way as for the REST API. A missing token gives the error `unauthenticated`. A wrong or expired token, an ended session or a deactivated account gives `invalid_token`.
2. `/ws` and `/sockjs/ws` follow the same rules.
3. When a login session ends or expires, every connection of that session is closed within 1 minute. A session ends on logout, a password change, an email change or deactivation, as in spec 005. From now on, when an admin changes the role of a staff user, all sessions of that person also end, and they have to log in again. An update that keeps the role ends no sessions.

**Listening to channels**

4. Only two channels can be listened to:

| Channel | Who |
|---|---|
| `/topic/questions/{questionId}` | Students enrolled in the course, the course owner and admins |
| `/user/queue/notifications` | Every account, which only receives its own notifications |

5. Other channels, and channels with wildcards such as `/topic/questions/*`, return `unauthorized`. A question that does not exist returns `question_lecture_not_found`. A student who is not enrolled gets `course_not_enrolled`.
6. The errors in rules 1, 5 and 7 are sent as a STOMP `ERROR` command with the error code in the `message` header. The server then closes the connection.

**Sending messages**

7. A client cannot send messages to any channel. Trying to returns `unauthorized`. The path `/app/chat/{questionId}` is removed.
8. When a new answer is saved, the server sends it to `/topic/questions/{questionId}`. If it cannot be saved, nothing is sent. Changing or deleting an answer sends nothing, as today.
9. The message keeps its current format, but `user` no longer has `email`.
10. This message is content of the Q&A page, not a notification. The settings in part C do not turn it off.
11. An error while sending in realtime does not make saving the answer fail.

### B. Notifications

**Types and recipients**

12. There are 5 types:

| `type` | When | Who receives it |
|---|---|---|
| `PURCHASE_COMPLETED` | An order succeeds and has at least one new course, including 0đ orders | The student who bought it |
| `NEW_QUESTION` | A student asks a new question | The course owner |
| `NEW_ANSWER` | There is a new answer | See rule 13 |
| `COURSE_REVIEWED` | An admin approves or refuses a course, or takes down a published one | The course owner |
| `PAYMENT_ACTION_REQUIRED` | An admin has to handle some money, see rule 15 | Every active admin |

13. For `NEW_ANSWER`:
    - When someone else answers, the student who asked the question is notified.
    - When the student who asked the question writes again, the course owner is notified.
    - Other people who answered the question before receive nothing.
14. For `COURSE_REVIEWED`, the notification depends on the result: `APPROVED`, `REFUSED` or `TAKEN_DOWN`. The last two include the reason the admin entered. An admin approving a course that is already published sends no notification.
15. `PAYMENT_ACTION_REQUIRED` is sent when there is a new item in one of the three lists that admins already have:

| `kind` | When | List |
|---|---|---|
| `REFUND` | A student paid for a course they already have, so the money has to be paid back | `GET /api/v1/admin/payments/refunds` |
| `REVIEW` | A payment is suspected of fraud, was taken by the bank but did not succeed at VNPay, has a wrong amount, or has no result from VNPay | `GET /api/v1/admin/payments/reviews` |
| `TRANSACTION` | Money arrived but matches no order, or the order was already paid | `GET /api/v1/admin/payments/transactions` |

16. A payment with two problems has two notifications. A review that is opened again after it was closed has a new notification. So does a transaction that returns to the list after an admin assigned it to an order.
17. For `NEW_ANSWER` and `COURSE_REVIEWED`, the person who answered or reviewed is not notified themselves. One example is an admin who approves their own course.
18. An account that is not active when the event is handled receives nothing, and does not receive it later when it is activated again.
19. Changing a question or an answer creates no notification.

**Saving and sending**

20. A notification is only created once the action that caused it has been saved. An error while creating or sending a notification does not make that action fail, and does not slow down the request.
21. Each account receives at most one notification per event, even if the system handles the event again.
22. When `realtime` is on for the type, the notification is shown in the bell and pushed to every connected tab of the recipient. When it is off, the notification appears in neither place.
23. When `email` is on for the type, the recipient is sent an email, whether or not they have the website open. It goes to the address the account has at the time of sending.
24. An email that cannot be sent is logged and not sent again, like the existing emails. The in-app notification is not affected, and the other way around.
25. A notification keeps the course title, lecture title and content from the time it was created, even if they are changed or deleted later.

**Content**

26. The API and realtime return `type` and `data`. The client shows the text in its own language. `data` contains:

| `type` | `data` |
|---|---|
| `PURCHASE_COMPLETED` | `order_id`, `courses` with `id`, `title`, `slug` |
| `NEW_QUESTION` | `course_id`, `course_title`, `course_slug`, `lecture_id`, `lecture_title`, `question_id`, `question_title`, `actor_name`, `excerpt` |
| `NEW_ANSWER` | Same as `NEW_QUESTION` |
| `COURSE_REVIEWED` | `course_id`, `course_title`, `result`, `reason` |
| `PAYMENT_ACTION_REQUIRED` | `kind`, `payment_id`, `order_id`, `transaction_id`, `amount` |

27. `excerpt` is at most the first 200 characters of the question's description or of the answer. `actor_name` is the full name of the person who wrote it. A field without a value is null.
28. `amount` is the amount to pay back (`REFUND`), the amount of the order (`REVIEW`) or the amount received (`TRANSACTION`).
29. Emails are in English, like the 4 existing ones. An email has the same information as `data`, and one button that opens the website.
    The link of the button comes from 5 configuration variables, which all default to the home page (`ui.url`). Once the website is ready, only the values have to change, not the code. A link can contain the placeholders in the table, and the system fills in the values of the notification, encoded for a URL.

| Environment variable | Used for | Available placeholders |
|---|---|---|
| `UI_LINK_MY_COURSES` | `PURCHASE_COMPLETED` | None |
| `UI_LINK_STUDENT_QUESTION` | `NEW_ANSWER` sent to a student | `{course_slug}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_QUESTION` | `NEW_QUESTION`, and `NEW_ANSWER` sent to the course owner | `{course_id}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_COURSE` | `COURSE_REVIEWED` | `{course_id}` |
| `UI_LINK_ADMIN_PAYMENTS` | `PAYMENT_ACTION_REQUIRED` | `{kind}` |

30. `data` and emails contain no email of another person, no bank account number and no transfer content. Content entered by people is shown as text, and never runs as HTML.

**The bell**

31. The list returns the notifications of the logged-in account, newest first. The parameters are `pageNum`, `pageSize` (default 20, at most 50) and `unread` (default false). `unread=true` only returns unread notifications.
32. Marking a notification as read several times still succeeds, and keeps the first time it was read. A notification that belongs to someone else, does not exist or was only sent by email returns `notification_not_found`.
33. "Mark all" only affects the account's own notifications that exist at that moment. It also succeeds when there is nothing to mark.
34. The read status is not pushed to other tabs in realtime. They show it after a reload.
35. Messages sent while a connection is down are not sent again over WebSocket. The client loads the list again after reconnecting.
36. People who are not logged in get `unauthenticated` from all 4 APIs.

### C. Settings

37. The new group `NOTIFICATION` follows the general rules of spec 008 (rules 008-1 to 008-7). It has no `enabled` field for the whole group.
38. Each type in rule 12 has two switches, `email` and `realtime`, both on by default.
39. Every change must contain all 5 types with both switches. A missing or null one returns `bad_request`, and nothing is saved.
40. The settings are read when the event is handled. Turning a type on again does not send earlier events. Turning it off does not remove notifications that are already in the bell.
41. When both switches are off, that type creates no notifications.

## Error codes

There is 1 new code:

| Code | `status` | `message` |
|---|---|---|
| `notification_not_found` | `"400"` | `Notification 57 not found` |

## Data

New table `notification`:

| Column | Content |
|---|---|
| `student_id`, `user_id` | The recipient. Always exactly one of the two |
| `type` | A type from rule 12 |
| `event_key` | The name of the event, so that it is not created twice (rule 21) |
| `data` | The content from rule 26, with field names in `snake_case` |
| `in_app` | False when `realtime` is off. Such a row is not shown in the bell, and only prevents a second email |
| `read_at` | Null means unread |

Deleting a staff user also deletes their notifications.

**`docs/sql/add_notifications.sql`**, run before deploying:

```sql
BEGIN;

CREATE TABLE IF NOT EXISTS public.notification (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    student_id bigint REFERENCES public.student (id),
    user_id bigint REFERENCES public."user" (id) ON DELETE CASCADE,
    type varchar(50) NOT NULL,
    event_key varchar(100) NOT NULL,
    data jsonb NOT NULL,
    in_app boolean NOT NULL,
    read_at timestamp(6),
    created_at timestamp(6),
    updated_at timestamp(6),
    CONSTRAINT notification_has_one_account CHECK ((student_id IS NULL) <> (user_id IS NULL)),
    CONSTRAINT uk_notification_student_event UNIQUE (student_id, event_key),
    CONSTRAINT uk_notification_user_event UNIQUE (user_id, event_key)
);
CREATE INDEX IF NOT EXISTS idx_notification_student ON public.notification (student_id, id);
CREATE INDEX IF NOT EXISTS idx_notification_user ON public.notification (user_id, id);

-- Hibernate creates this check with the groups that exist at that time, and does not update it for new ones.
ALTER TABLE public.setting DROP CONSTRAINT IF EXISTS setting_key_check;

COMMIT;
```

While the Vietnamese version was being written, the script was run twice on PostgreSQL 16 with `elearning_data.sql` and a `setting` table that still had the old constraint. After that, the `NOTIFICATION` group could be saved, a repeated event created no second row, and deleting a staff user also deleted their notifications.

## Examples

`PUT /api/v1/admin/settings/notifications`, which is also the `data` of the response:

```json
{
  "purchase_completed": { "email": true, "realtime": true },
  "new_question": { "email": true, "realtime": true },
  "new_answer": { "email": true, "realtime": true },
  "course_reviewed": { "email": true, "realtime": true },
  "payment_action_required": { "email": true, "realtime": false }
}
```

`GET /api/v1/notifications?unread=true`:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 57,
        "type": "NEW_ANSWER",
        "data": {
          "course_id": 12,
          "course_title": "Spring Boot",
          "course_slug": "spring-boot",
          "lecture_id": 40,
          "lecture_title": "Transactions",
          "question_id": 8,
          "question_title": "When does it roll back?",
          "actor_name": "Tran Thi B",
          "excerpt": "Only for unchecked exceptions by default."
        },
        "read": false,
        "created_at": "2027-01-15T10:30:00"
      }
    ]
  }
}
```

`GET /api/v1/notifications/unread-count` returns `{ "count": 3 }` as `data`.

A message on `/user/queue/notifications` is one element of `content` above, without the outer `status`, `message` and `data`.

## Notes for planning

**Part A**

- **Rule 1:** a browser cannot send its own headers when it opens a WebSocket, so the token is in the `CONNECT` command, and a `ChannelInterceptor` checks it as in [Spring's documentation](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/authentication-token-based.html). `/ws/**` and `/sockjs/**` stay `permitAll`. The token check in `JWTAuthenticationFilter` should be moved out so that both can use it.
- **The name of the connected person** (`Principal`) must contain the kind of account and the id, for example `STUDENT:5`. With an email, a student and a staff user who share one would receive each other's notifications.
- **Rule 1, connecting twice:** a second `CONNECT` on a connection that is already logged in returns `unauthorized`. Otherwise someone could subscribe with account A, connect again as account B, and keep the channels of A after A is deactivated.
- **Rule 3:** a job runs every 30 seconds, so that 1 minute is enough even in the worst case. It asks for the sessions of the open connections in one query, and closes the connections whose session is no longer active. This query must not update `last_seen_at`. `common` must not depend on `identity`, so add a method to the `TokenSessions` interface.
- **Rule 3, role changes:** `UserServiceImpl.update` already calls `endAllOfStaff` for a changed email, a new password and a deactivation. Only a changed role has to be added. The test `otherStaffUpdatesEndNoSession` in `LoginSessionTest` checks the old rule, so its part about roles has to follow the new one.
- **Rule 4:** the access to a question belongs to `discussion`, while `WebSocketConfig` is in `common`. This needs an interface in `common` that `discussion` implements, like `TokenSessions`. `EnrollmentLookup.requireCourseAccess` reads the account from `SecurityContextHolder`, which is not filled in an interceptor. It has to be set before the check and cleared right after it.
- **Rule 5:** the simple broker [supports channels with wildcards](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/handle-simple-broker.html), so compare with a list of allowed channels, not of forbidden ones.
- **Rule 6:** the client must wait for `CONNECTED` before it subscribes, as STOMP libraries do. Otherwise the connection is still closed after a refusal, but the `ERROR` command can get lost.
- **Rule 7:** block every `SEND` command in the interceptor, and also `MESSAGE`, because Spring broadcasts a client's `MESSAGE` in the same way.
- **Keeping connections open:** turn on the heartbeat of the simple broker (needs a `TaskScheduler`). A connection that waits for notifications is often silent for a long time, so a proxy may close it without a heartbeat.

**Part B**

- **Direction of dependencies:** `notification` listens to events in the `api/` of `course`, `order`, `payment` and `discussion`. None of them depends on `notification`. `discussion` has no `api/` yet.
- **Events should contain only ids, enums and amounts, no titles or content.** The `serialized_event` column of Spring Modulith 2.2 declares no length, so Hibernate creates it as `varchar(255)`. A longer event would break the very action being saved. `notification` reads the content itself when it handles the event. If the question or answer has been deleted by then, skip it.
- **Two steps:** the first listener saves the `notification` rows with `insert ... on conflict do nothing`. Each new row publishes its own event. Do not put the ids of several admins into one event, because of the limit of 255 characters above. Two other listeners then push it in realtime and send the email. All these listeners use `Propagation.NOT_SUPPORTED`, like `VerificationCodeRequestedEventListener`. A listener with a transaction holds one database connection while it needs a second one to complete its event, so an event for many admins would use up the connection pool.
- **Do not send emails directly in the listener of `OrderCompletedEvent`.** `PurchaseEventRetry` runs every failed listener of this event again, up to 10 times, so a failed email would be sent again, against rule 24.
- **`event_key`:** `order:{id}`, `question:{id}`, `student-answer:{id}`, `user-answer:{id}`, `refund:{payment_id}`, `transaction:{id}:{reason}`. A course review and a reopened payment review can happen several times with the same id, so their events need their own UUID. The key of a transaction needs the `reason`: a `NO_CODE` transaction that an admin assigns to an order with a different amount becomes `MISMATCHED`, and returns to `UNMATCHED` with `ALREADY_PAID` when other money pays the order. With only `transaction:{id}`, the second notification would be lost.
- **Rule 12:** `OrderCompletedEvent` has empty `course_ids` when the student already has every course of the order. Then there is only a `REFUND` notification for admins.
- **Rule 15:** `PaymentReviewEvent` is also published when an admin closes a review, so it cannot be used for notifications. New events are needed, published in `recordRefund`, `PaymentOutcome.startReview`, and **every** place that moves a transaction to `UNMATCHED`: `leaveToAdmin`, `saveDoublePayment`, and `settleMismatched` when it is called from `PaymentOutcome.complete`. `settleMismatched` only returns the number of changed rows, so the ids of the transactions have to be read to create a notification for each. Running `recordRefund` again for the same order must not create a second notification.
- **A course title can contain line breaks.** Remove them before using it in the subject of an email. In templates, use `th:text`, not `th:utext`.
- **Rule 29:** declare the links in `application.yml` under `ui`, next to `forgot-password`. Placeholders are written as `{...}`, without `$`, so that Spring does not take them for its own. Values have to be encoded for a URL when they are filled in, because the slugs of old courses can contain accented letters and brackets:

```yaml
ui:
  links:
    my-courses: ${UI_LINK_MY_COURSES:${ui.url}}
    student-question: ${UI_LINK_STUDENT_QUESTION:${ui.url}}
    instructor-question: ${UI_LINK_INSTRUCTOR_QUESTION:${ui.url}}
    instructor-course: ${UI_LINK_INSTRUCTOR_COURSE:${ui.url}}
    admin-payments: ${UI_LINK_ADMIN_PAYMENTS:${ui.url}}
```

**Part C**

- Add `NOTIFICATION` to `SettingGroup`, and use `SettingStore` like `RevenueShareService`. The record and the controller are in `notification`. Use `Boolean` with `@NotNull`, and `@Valid` for each type.
- Tests with a new database do not find the old `setting_key_check` constraint, as spec 013 says.

## Done when

### A. WebSocket security

- [x] Connecting without a token, with a wrong or expired token, with the token of an ended session and with that of a deactivated account is refused with the right code, on both `/ws` and `/sockjs/ws`.
- [x] An enrolled student, the course owner and an admin can listen to a question. A student who is not enrolled, another instructor and a student with the same email as the course owner cannot.
- [x] `/topic/questions/*`, `/topic/**` and unknown channels are refused.
- [x] Sending to `/app/chat/1` and `/topic/questions/1` is refused, and listeners receive nothing.
- [x] Answers from students and from staff reach the listeners without the client sending them again. The messages contain no email.
- [x] When saving an answer fails, no message is sent.
- [x] After a logout, the connections of that session are closed within 1 minute. Connections of other sessions stay open.
- [x] An admin changes the role of a staff user: the old token returns `invalid_token`, and the connection is closed within 1 minute. After an update of the name with the same role, the session still works.

### B. Notifications

- [x] Each type in rule 12 creates the right notification for the right people, both by email and in the app.
- [x] A 0đ order has a notification. An order with only owned courses does not report a successful purchase, and admins receive `REFUND`.
- [x] The three cases in rule 13 are right. A person who answers their own question is not notified.
- [x] Approving, refusing and taking down a course have the right `result` and reason. Approving a published course again, and an instructor unpublishing their own course, create no notification.
- [x] Each place that moves a transaction to `UNMATCHED` creates one notification for each active admin. An admin closing a review creates none.
- [x] A `NO_CODE` transaction is assigned to an order with a different amount, and other money then pays the order: each admin has two `TRANSACTION` notifications for that transaction.
- [x] A student and a staff user with the same email, or the same id, do not receive each other's notifications, through the API or in realtime.
- [x] A deactivated account receives no email and has no new row.
- [x] When the mail server fails, the question is still saved, the notification is still shown in the app, and the email is not sent again.
- [x] A person who did not have the website open sees the notification when they load the list. A person with 2 open tabs receives it in both.
- [x] Renaming a course or deleting a question does not change old notifications.
- [x] A course title with `<script>` and line breaks is shown as plain text in the email, and the email is still sent.
- [x] Without any of the variables, the button in all 5 types of email opens `ui.url`. With `UI_LINK_STUDENT_QUESTION` set to `https://example.com/learn/{course_slug}?question={question_id}`, the email has the right slug and id. A slug with Vietnamese accents still gives a working link.
- [x] The list, `unread`, the unread count and the paging are right. A `pageSize` of 51 returns the same error as other APIs with paging.
- [x] Reading another person's notification returns `notification_not_found` and changes nothing. Reading twice keeps the first time.

### C. Settings

- [x] Before anything is saved, the API returns all 10 switches on.
- [x] Each combination of `email` and `realtime` gives the result of rules 22, 23 and 41.
- [x] A missing type, a missing switch or a null value returns `bad_request`, and nothing is saved.
- [x] Students and instructors get `unauthorized`, and people who are not logged in get `unauthenticated`.
- [x] With every switch off, the 4 account emails are still sent.

### General

- [x] Handling the same event twice, also at the same time, creates only one notification and one email per person (tested on PostgreSQL).
- [x] Two requests that mark as read at the same time both succeed.
- [x] Deleting a staff user who has notifications does not fail.
- [x] Running the script twice on an old database gives no error. After that, the new settings can be saved.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **Part A does not break the current website,** because `elearning_ui` has no WebSocket code yet. Any other client that listens to Q&A in realtime cannot connect until it sends a token. Creating and viewing answers through REST works as before.
- **Staff whose role changes have to log in again.** Until now, the new role applied at once without a new login.
- **Parts B and C do not break existing clients,** because they only add APIs. Emails work right after the deployment. The bell and realtime are only visible once a client uses those APIs.

## Settled questions

thuan approved the spec with the first 5 suggestions. Questions 6 to 8 came up when the spec was checked against the code, and were settled on 2026-12-27.

1. **Include the 5 types in rule 12, each with its own email and realtime switch, all on by default?** Yes. A published course taken down by an admin is part of `COURSE_REVIEWED`.
2. **With `realtime` off, is the notification still shown in the bell?** No (rule 22).
3. **Who is notified of a new answer?** The person who asked the question. When that person writes again, the course owner is (rule 13).
4. **In which language are the emails?** English, like the 4 existing ones.
5. **Is a failed email sent again?** No, because there is an in-app notification.
6. **Does changing the role of a staff user end their login sessions?** Yes (rule 3). Otherwise, an open connection could keep the old admin access for up to 15 days.
7. **If saving a notification fails, is it tried again?** No, except for `PURCHASE_COMPLETED`, whose event the existing job already runs again. The risk is listed below.
8. **How many pull requests?** Two: part A, then parts B and C.

## Known risks, not covered

- **The daily email limit.** The app sends through `smtp.gmail.com`. A personal Gmail account is limited to about [500 emails per day](https://support.google.com/mail/answer/22839?hl=en), and paid Google Workspace to [2,000](https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace). Notifications share this limit with verification codes, so once it is reached, **new people cannot register** for up to 24 hours. When the number of emails grows, an admin should turn off the emails of `NEW_QUESTION` and `NEW_ANSWER`, or the app should move to a separate email service.
- **One student can cause an instructor to receive very many emails,** because the number of questions is not limited yet. This should be part of the Q&A spec.
- **Only one backend instance works.** The broker is in memory, so people on one instance do not receive messages from another. The bell and emails are still right.
- **The Q&A APIs still return the emails** of people who ask and answer to everyone in the course. This spec only removes the email from realtime messages.
- **When another admin has already handled the money,** the notifications of the other admins stay unread.
- **A SePay transaction that was not handled in time** (`PROCESSING_FAILED`) has no notification, because it is only calculated when an admin opens the list.
- **When content was deleted,** old notifications still contain its id.
- **The `notification` table keeps growing,** because old notifications are not deleted.
- **If the app stops suddenly** while sending, that email can be lost.
- **If saving a notification fails,** or the app stops before it is saved, that notification is lost both in the bell and by email. Only `PURCHASE_COMPLETED` is tried again. The question, the answer, the course status and the payment lists are still right.
- **An order with only owned courses** can wrongly report a successful purchase if the app stops right after handling the order. `PaymentCompletedEvent` is then handled again, and the second `OrderCompletedEvent` contains every course of the order.
