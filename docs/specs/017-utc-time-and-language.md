# 017: UTC time and language

**Status:** Approved by thuan on 2026-12-28. Not coded yet. Checked against the code later that day, which changed rules 6, 7, 10, 18 and 19, the context, the plan notes and the section about spec 016.
**Modules:** `common`, `identity`, `notification`, and every module that returns times
**Related:** "Rule 011-35" means rule 35 of `docs/specs/011-coupons-and-promotions.md`. This spec replaces rule 011-35 (times of coupons, promotions and orders), the part of rule 013-9 about months in Vietnam time, rule 015-29 (emails in English), and parts of the rules 016-29, 016-34, 016-35, 016-43 and 016-46, see "Changes to spec 016".

The spec has 2 parts, done in 2 pull requests, part A first. Both start from the code of spec 016, which is already coded.

- **A. UTC time:** the server saves and returns only UTC. Times that people enter are sent in their own time, and the server converts them.
- **B. Language:** error messages, emails, statistics labels and Excel files in Vietnamese or English.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Every API with times | | | Responses have one format: `2026-12-27T16:30:00Z` |
| Create and update coupons and promotions | As today | Admins | `start_time` and `end_time` are local times, with an optional `timezone` |
| Order list for admins | `GET /api/v1/admin/orders/paging` | Admins | `from` and `to` instead of `date`, with an optional `timezone` |
| Revenue over time, revenue per course | `GET /api/v1/statistic/time`, `/statistic/course` | Admins, instructors | Days, months, `from` and `to` follow the account's `timezone`. Labels follow its `language` |
| Excel files of the statistics | `/api/v1/statistic/time/export`, `/statistic/course/export` | Admins, instructors | Titles and labels follow the account's `language` |
| Instructor payouts | As today | Admins, instructors | The month follows the instructor's `timezone` |
| Update a profile | `PUT /api/v1/students/profile`, `PUT /api/v1/admin/users/{id}` | Students, staff | New optional fields `timezone` and `language`. For students, the names are optional too |
| Get a staff user | `GET /api/v1/admin/users/{id}` | Admins | Also returns `timezone` and `language` |
| Every API that returns errors | | | `message` follows the `Accept-Language` header |
| Every API that returns courses | | | `total_duration_course` is a number of seconds, no longer text |

## Context

The points below come from the code on `dev`, which includes spec 016.

**Time**

- **The database mixes two kinds of time.** `created_at`, `updated_at` and some other columns use the server's time, which is UTC in Docker. Payments, coupons, promotions, earnings, `orders.completed_at`, videos and learning progress use Vietnam time (`VietnamClock`). The columns have no time zone, so nothing shows which kind they hold.
- **The API returns four formats:** `27/12/2026 23:30:00`, `2026-12-27T23:30:00` without a time zone, ISO with `Z` (login sessions), and the text "tháng 12 năm 2026" (lectures and quizzes). A client cannot convert them to the viewer's time.
- **Requests use another format than responses:** `yyyy-MM-dd HH:mm:ss`, so a client has to convert a value before sending it back.
- **The total duration of a course is Vietnamese text:** "5 phút 30 giây" or "2 giờ 15 phút", so a client cannot translate or reformat it.

**Language**

- **`AppLocaleResolver` has no effect.** Spring only uses the bean named `localeResolver`, and this class is registered as `appLocaleResolver`. This was confirmed by running it.
- **`messages_vi.properties` is not used.** Nothing calls `MessageUtil`, and many keys in the file no longer exist in `ErrorCode`.
- **112 error codes, 182 validation messages and all 5 email templates are hardcoded in English.**
- **The statistics mix two languages:** the labels are `Th 1` and `Day 1`, and the Excel titles are Vietnamese.

**Profile**

- **The student profile update does not check the names.** `StudentController.updateProfile` has no `@Valid`, so a missing name is saved as null. Students from GitHub with a name of one word have an empty last name.

## Decided

- The server only saves and returns UTC. The client shows times in its own time zone.
- Times that people enter are sent in their local time. The time zone comes from the request, or from the account, and the server converts to UTC.
- Responses use one format, and requests use one format.
- Payout months follow the time zone of each instructor.
- There is no time zone variable (`APP_BUSINESS_ZONE`).
- Course durations are returned in seconds, as part of this spec.
- No script for existing data is needed, because it is only dev test data.
- Support `vi` and `en`. Errors follow the language of the request. Emails, statistics and Excel files follow the language of the account.
- Technical errors, such as malformed JSON, are translated too.
- New accounts take their language from `Accept-Language`. Existing accounts keep English.
- Do not translate course content.
- The configuration is in `application.yml`.

## Terms

- **Point in time:** an exact moment, such as when an order was placed. A date of birth and a payout month are not points in time.
- **Local time:** a date and time without a time zone, such as `2027-02-01T00:00:00`.
- **Time zone of the request, time zone of the account:** see rules 9 and 17.
- **Language of the request:** the language chosen from the `Accept-Language` header (rule 21).
- **Language of the account:** the `language` saved for a student or a staff user.

## Do

- Move every point in time in the code to UTC.
- Use one time format for responses and one for times that people enter.
- Save a time zone for each account, and use it for statistics and payouts.
- Return course durations in seconds.
- Translate error messages, emails, statistics labels and Excel files into Vietnamese and English.
- Let each person choose their language.
- Put the languages and the UTC connection in `application.yml`.

## Don't

- Do not return times in the time zone of an account. Responses always have UTC.
- Do not guess the time zone from the IP address, the country or the language.
- Do not fix existing data, and do not change the type of existing columns.
- Do not show times in emails. No email has one today.
- Do not change `date_of_birth`, or `month` in the instructor payouts.
- Do not translate what people wrote, category names, logs or the Swagger documentation.
- Do not add a CSV file. The statistics are still exported as `statistics.xlsx`.
- Do not change `duration` and `formatted_duration` (`02:05`) of lectures. They do not depend on the language.
- Do not change the language of VNPay's payment page.
- Do not change the error codes in `data`, or `status`.
- Do not add a third language.
- Do not include website changes, and do not update the documents in `docs/`.
- Do not add dependencies to `pom.xml`.

## Rules

### A. UTC time

**Saving**

1. Every point in time is an exact moment and is saved in UTC. This applies to every table.
2. The results are the same whatever the time zone of the server or the database.

**Responses**

3. Every point in time in a response uses ISO 8601 in UTC and ends in `Z`: `2026-12-27T16:30:00Z`. Decimals of a second appear only when there are any, up to 6. This also applies to realtime messages.
4. No response contains a time with an offset such as `+07:00`, or a time written as text. The client converts to the viewer's time. This includes `updated_at` of lectures and quizzes, instead of the text "tháng 12 năm 2026".
5. A field without a value is `null`, and no longer an empty string.

**Times that people enter**

6. `start_time` and `end_time` of coupons and promotions, and `from` and `to` of the order list and of the revenue per course, are sent as local times: `2027-02-01T00:00:00`. The seconds can be left out, as browsers do: `2027-02-01T00:00` means the same. The server reads them in the time zone of rule 9 or rule 11, converts them to UTC, and saves or filters with that.
7. Anything else returns `bad_request`, and nothing is saved: a `Z` or an offset such as `2027-01-10T12:00:00+07:00`, a date that does not exist such as 31 February, the old format `2027-01-10 12:00:00`, a fraction of a second such as `2027-01-10T12:00:00.5`, a number, or a string with only a number.
8. `content_updated_at` is the only exception, because nobody enters it. The admin sends back exactly the value they received, with `Z` and all 6 decimals, and can approve the course as today.
9. The time zone of the request:
   - Coupons, promotions and the order list take an optional `timezone`: a field in the body, or a URL parameter for the list. Without it, the time zone of the account is used (rule 17).
   - A time zone is an IANA name such as `Asia/Ho_Chi_Minh`, `Asia/Saigon` or `UTC`. An offset such as `+07:00`, `GMT+7`, an old name such as `SystemV/PST8`, an empty string and a name that does not exist return `bad_request`.
   - Where clocks change for summer time: a local time that is skipped moves forward by the skipped hour, and a local time that happens twice means the first one.
10. The order list for admins is filtered by `from` and `to`, instead of `date`. Both are optional, and both are included. `to` includes that whole second, like in the revenue per course: with `23:59:59`, an order at 23:59:59.5 is in the list. `from` after `to` returns `bad_request`.

**Statistics and payouts**

11. Statistics always use the saved time zone of the caller: `year`, `month` and the periods of the revenue over time, `from` and `to` of the revenue per course, and the Excel files. They have no `timezone` parameter, because an instructor's statistics have to match the payouts.
12. The month of an earning and of a payout (spec 013) follows the saved time zone of **the instructor**, also when an admin looks at it:
   - For the same instructor, the statistics of a month and the payout of that month always count the same orders.
   - An admin can pay a month once it has ended in every time zone, which is from 12:00 UTC on the 1st (19:00 in Vietnam). Before that, it returns `bad_request`, like the current month.
   - `payable_amount` counts the earnings before the instructor's current month.
   - After a change of time zone, unpaid earnings and statistics follow the new one. Payouts that were already made do not change, and no earning is lost or paid twice.

**Payment gateways**

13. VNPay and SePay require Vietnam time in their data. The system converts it to UTC as soon as it is received, and back when it is sent. This is the only time zone other than UTC written in the code, and it is a constant, not a setting.
14. `expires_at` with SePay's QR code is returned to the client as in rule 3.

**What stays the same**

15. Orders still expire after 15 minutes. `date_of_birth` is still `yyyy-MM-dd`, and `month` is still `yyyy-MM`. They are not points in time, so they do not change with the time zone.

**Course duration**

16. `total_duration_course` is a whole number of seconds in every API that returns courses. "5 phút 30 giây" becomes `330`. The client shows it in the viewer's language. A course without videos has `0`. Responses that do not calculate the duration (create, update and the admin list of courses) return `null` instead of an empty string.

**Time zone of the account**

17. Students and staff have a `timezone`, with the same values as in rule 9. New and existing accounts have none, and count as `UTC` until they set one. The server never sets it by itself.
18. `timezone` and `language` are changed with the existing profile update: `PUT /api/v1/students/profile` for students and `PUT /api/v1/admin/users/{id}` for staff. There is no separate API. Both fields are optional: a missing field or null keeps the saved value. In the student update, this also applies to `first_name` and `last_name`, so a student without a last name can save a time zone. An empty name is saved, as today. The staff update still needs all its other fields, as today. A wrong time zone name, or a language other than `vi` and `en`, returns `bad_request`, and nothing of the profile is saved. Who may update which profile stays as today, so an admin can also change them for a staff user.
19. `user.timezone` is in the responses to a login and a profile update, so the client knows when to send the browser's. `GET /api/v1/admin/users/{id}` returns `timezone` and `language` too, so an admin sees the current values. The profile in `GET /api/v1/users/{id}` returns neither. A change does not move any saved time, such as the start of a coupon.

### B. Language

**Choosing the language**

20. There are two languages, `vi` and `en`. The default is `en`.
21. The language of the request is the first supported language in `Accept-Language`, in the header's order of preference. `vi-VN` counts as `vi`. For example, `fr,vi;q=0.5` gives `vi`. When the header is missing, malformed, or has only other languages, the default is used, without an error.

**Error messages**

22. The `message` of every error follows the language of the request, even when the caller is logged in and has another `language`. This includes the errors for not being logged in, having no permission, and validation.
23. The words that the system puts into a message are translated too: the password requirements, what a course is missing, the number of correct answers, and why a payment could not be verified.
24. Technical errors are translated too. The `message` is a fixed text, and the technical detail from a library or an outside service is only in the log:

| Case | English | Vietnamese |
|---|---|---|
| The JSON is malformed or missing | `The request body is missing or is not valid JSON` | `Nội dung gửi lên bị thiếu hoặc không phải JSON hợp lệ` |
| A field has the wrong type, or a time breaks rule 7 | `Invalid value for field 'start_time'` | `Giá trị của trường 'start_time' không hợp lệ` |
| A URL parameter has the wrong type | `Invalid value for parameter 'from'` | `Giá trị của tham số 'from' không hợp lệ` |
| An email cannot be sent | `Failed to send email` | `Không gửi được email` |
| A file cannot be stored or read | `Media operation failed` | `Không xử lý được file` |
| An Excel file cannot be created | `Failed to export data` | `Không xuất được dữ liệu` |

Only field names, parameter names and enum values stay as they are inside a text, because the client has to send them exactly like that.

25. `status`, the error code in `data`, and the `message` `success` do not change. The English texts stay as they are today, except those in rule 24.
26. Responses to VNPay (IPN) and SePay (webhook) do not depend on the language. WebSocket errors still contain only the code.
27. Logs are always in English.

**Language of the account**

28. Students and staff have a `language`, which is always one of the supported ones.
29. The first value:

| Account | `language` |
|---|---|
| Registered by email | Language of the registration request |
| First login with Google or GitHub | Language of the request that creates the account |
| Staff created by an admin | The default, because the request comes from the admin and not from that person |
| Accounts from before the deployment | `en` |

30. A student and a staff user with the same email are two separate accounts. Logging in or registering again does not change `language` or `timezone`.
31. `language` is changed with the profile update, as in rule 18.
32. `user.language` is in the responses to a login and a profile update, so the client can show the right language straight after the login.
33. A profile update without `language` or `timezone`, sent at the same time as one that changes them, does not undo the change.

**Emails**

34. Every email uses the `language` of the recipient **at the time of sending**, for the subject, the text and the button. This applies to the 4 account emails and the 5 notification types of spec 015.
35. When an event goes to several admins, each gets it in their own language.
36. For an email change, both addresses get the `language` of that student.
37. Amounts follow the language: `1,000,000 VND` or `1.000.000 VND`.
38. What people wrote, such as course titles and questions, stays as it is.
39. The bell and realtime do not change. They still return `type` and `data`, and the client writes the text (rule 015-26).

**Statistics and Excel files**

40. Every text in the statistics follows the **current** `language` of the logged-in person: the labels in `GET /statistic/time`, and the column titles, labels and sheet name in the Excel files. It is read from the account each time, not from `Accept-Language`, so after a change the next chart and the next file are in the new language:

| Where | `en` | `vi` |
|---|---|---|
| Label of a month | `Month 1` | `Th 1` |
| Label of a day | `Day 1` | `Ngày 1` |
| Titles, over time | `No.`, `Period`, `Total (VND)` | `Stt`, `Thời gian`, `Tổng tiền (đồng)` |
| Titles, per course | `No.`, `Course`, `Quantity`, `Total (VND)` | `Stt`, `Tên khóa học`, `Số lượng`, `Tổng tiền (đồng)` |
| Sheet name | `Statistics` | `Thống kê` |

41. The numbers, the order of the rows and columns, the course titles and the file name `statistics.xlsx` are the same in both languages.

## Configuration

Add to `application.yml`. `application-dev.yml` and `application-prod.yml` do not need to repeat it, because they inherit from this file:

```yaml
spring:
  datasource:
    hikari:
      # SQL date functions give the same result whatever the time zone of the server.
      connection-init-sql: "SET TIME ZONE 'UTC'"
  messages:
    basename: messages/messages
    encoding: UTF-8
    fallback-to-system-locale: false

app:
  language:
    default: ${APP_DEFAULT_LANGUAGE:en}
    # Each one needs its own file in resources/messages.
    supported: en, vi
```

| Environment variable | Default | Meaning |
|---|---|---|
| `APP_DEFAULT_LANGUAGE` | `en` | Default language (rules 20, 21 and 29) |

42. The variable is optional, so `.env` does not have to change for the deployment.
43. With a default language that is not in `supported`, the app does not start, and the log names the wrong setting.
44. There is no time zone setting. Time zones only come from requests and accounts (rules 9 and 17).

**Two settings that are often suggested are left out:**

- `spring.jackson.time-zone`: an `Instant` is always returned with `Z`. A test with Vietnam time gave the same result.
- `hibernate.jdbc.time_zone`: `Instant` does not need it, and it moves every field that is still a `LocalDateTime` by 7 hours when the server runs in Vietnam time. A test showed exactly that.

## Error codes

There are no new ones.

## Data

There is no script.

- **Time:** existing columns keep their type `timestamp`, and hold UTC from now on. A new database gets `timestamptz` columns. The code works with both.
- **Time zone:** `student` and `user` get a column `timezone varchar(50)`, which can be null. `ddl-auto: update` creates it, and existing accounts stay null.
- **Language:** `student` and `user` get a column `language varchar(10) NOT NULL DEFAULT 'en'`. `ddl-auto: update` creates it when the app starts, so existing accounts get `en`. This was tried on a table with data. There is no `CHECK` constraint, so a later language needs no database change.

## Examples

`POST /api/v1/admin/coupons`:

```json
{
  "code": "TET2027",
  "discount_percent": 20,
  "max_uses": 100,
  "start_time": "2027-02-01T00:00:00",
  "end_time": "2027-02-10T23:59:59",
  "timezone": "Asia/Ho_Chi_Minh"
}
```

The database and the response have the same moments in UTC: `"start_time": "2027-01-31T17:00:00Z"` and `"end_time": "2027-02-10T16:59:59Z"`. An admin whose account already has `Asia/Ho_Chi_Minh` gets the same result without `timezone`.

A request with `Accept-Language: vi-VN,vi;q=0.9,en;q=0.8` and a weak password:

```json
{
  "status": "400",
  "message": "Mật khẩu phải có ít nhất 8 ký tự và chứa một chữ số",
  "data": "password_policy_violated"
}
```

The same request with `Accept-Language: en`:

```json
{
  "status": "400",
  "message": "Password must have at least 8 characters and contain a number",
  "data": "password_policy_violated"
}
```

`PUT /api/v1/students/profile`, to change only the two settings:

```json
{
  "id": 12,
  "timezone": "Asia/Ho_Chi_Minh",
  "language": "vi"
}
```

The response has the updated profile, with `timezone` and `language`.

## Notes for planning

**Part A**

- **Rule 1, no script needed:** an `Instant` reads and writes UTC correctly both on the old `timestamp` columns and on the `timestamptz` columns that Hibernate creates in a new database. This was tried on PostgreSQL 16 with the JVM in Vietnam time, for reading, writing, filtering by a range and a native query.
- **Rule 1:** change every `LocalDateTime` field of the entities to `Instant`, including `AbstractAuditEntity`. The columns of `login_session` and TOTP already are `Instant`. Remove the conversion through `ZoneId.systemDefault()` in `SessionVm`.
- **One source of time:** replace `VietnamClock` with a class that returns an `Instant` in microseconds, and use it as well wherever `LocalDateTime.now()` is called today. `PurchaseApiTest`, `LearningApiTest`, `VideoApiTest`, `CoursePriceCacheTest` and a few other tests use `VietnamClock`, so they have to change too.
- **Rules 3 to 5:** the VMs return `Instant` instead of `String`, and Jackson writes it. `DateTimeUtils` loses its methods that turn times into text. `QuestionLectureServiceImpl.PostedAnswer` keeps the time of an answer only because the response has it as text. With an `Instant` in the response it can go.
- **Rules 6 and 7:** the request fields and parameters are `LocalDateTime`, converted with `ZonedDateTime.ofLocal(time, zone, null)`, which already does what rule 9 says about summer time. Jackson must not accept a `Z`, an offset or a number here, so one strict deserializer and one converter are needed, shared by all these fields, like `WholeNumberDeserializer`. They accept a time with or without seconds, and refuse fractions.
- **Rule 8:** `content_updated_at` stays an `Instant`. Jackson also accepts `+07:00` and the number `1799550000` for it, even inside a string, so it needs the same kind of check.
- **Rule 9, checking a time zone:** compare it with `ZoneId.getAvailableZoneIds()`, and do not only call `ZoneId.of`, which also accepts `+07:00` and `GMT+7`. Leave out the names that start with `SystemV/`: Java knows 13 of them on JDK 21, but PostgreSQL does not, so a query with one would fail. All other names of Java exist in PostgreSQL 16. `Asia/Saigon` has to be accepted, because some browsers return this old name for Vietnam.
- **Rule 11, queries:** filter by a range `>= start` and `< end` converted to UTC. To group by day or month, use `cast(column as timestamptz) at time zone :timezone`. Without the `cast`, old `timestamp` columns are converted in the wrong direction. This was tried: 23:00 UTC on 31 January became 06:00 on 1 February on both column types, with the `connection-init-sql` from the configuration.
- **Rule 11, not tried yet:** `OrderDetailRepository.findDailyRevenue` groups by `cast(o.completedAt as LocalDate)`. With `:timezone` in both `select` and `group by`, PostgreSQL gets two different parameters and refuses the query. Group by the position or an alias of the column instead. Also check first how to write `at time zone` in JPQL, or use a native query.
- **Rule 12, queries:** the end of the month differs per instructor, so `findDue` compares `earnedAt` with `cast(:start as timestamp) at time zone coalesce(u.timezone, 'UTC')`, in the list and in the count. This was tried with instructors in Vietnam, in New York and without a time zone, on both column types. `markPaid` and `findBalance` handle one instructor, so Java can calculate the moment for them.
- **Rule 12, finished month:** a month has ended everywhere when it has ended in `Etc/GMT+12` (UTC-12), the last time zone. `requireFinished` can use that as a constant.
- **Rule 10:** four queries in `OrderRepository` use `DATE()` on the `date` string. Replace that with a range on `created_at`. For `to`, convert to UTC, add one second and compare with less than, like `StatisticService.getByCourse` does.
- **Rule 13:** this covers `VNPayConfig`, `VNPayQueryClient`, `PaymentServiceImpl.findPayDate` and `SePayTransferVM.transactionDate`. This time zone is a constant in the `payment` module.
- **Rule 16:** remove `CourseServiceImpl.convertSeconds`, and change the type of the field in `CourseVM` and `CourseListGetVM`. The best sellers, the course search and the courses of a category are cached in Redis for 5 minutes with the old text. Reading these caches right after the deployment fails, and `LoggingCacheErrorHandler` then falls back to the database, so the caches do not have to be cleared.

**Part B**

- **Rule 21:** keep the matching of `AppLocaleResolver`, but register it under the bean name `localeResolver`. `Locale.LanguageRange.parse` throws `IllegalArgumentException` for a malformed header, so handle that. Remove the custom `messageSource` bean, because `spring.messages` replaces it. Remove `MessageUtil` and the old lines in both `messages` files.
- **Rule 22:** `ApplicationException` builds the English text when it is created. It also has to keep the arguments, so that `GlobalExceptionHandler` can translate. `getMessage()` stays English for the logs.
- **Not logged in:** `AuthEntryPointException` runs in a filter, before Spring MVC chooses a language. It has to call the `LocaleResolver` directly, and not read `LocaleContextHolder`.
- **Arguments in a text:** keep `%s` and `String.format`. With `{0}` of `MessageFormat`, id 1234 would become `1,234`, and the `'` in English texts would be lost. Where Vietnamese needs another order, write `%2$s`.
- **Validation:** change `message = "..."` to a key such as `"{...}"`, which Spring Boot looks up in the `messages` files. Some places, such as `@NotBlank String code`, have no `message`, and Hibernate Validator has no Vietnamese texts, so the `jakarta.validation.constraints.*` keys need a translation too.
- **Rule 23:** `PasswordRequirements`, `CourseServiceImpl.requireReady`, `LectureServiceImpl`, `QuestionServiceImpl` and `PaymentController` pass English words as arguments. `PaymentConfirmation.ipnMessage` must stay English for VNPay.
- **Rule 18:** `StudentController.updateProfile` needs `@Valid` for the checks of `timezone` and `language`. Remove `@NotBlank` from the names in `StudentPutVM` at the same time, because it would start to work and refuse students without a last name.
- **Rule 33:** both profile updates already lock the row (`findByIdForUpdate`), so it is enough to set a field only when the request has it.
- **Rule 34:** `StudentSecret` and `TotpService.findOwnerEmail` also have to return the language. The templates use `#{...}` and `th:lang`, so each email still has only one file.
- **Rule 24:** the path in Jackson's exception gives the field name. `MAIL_SEND_FAILED`, `MEDIA_UPLOAD_FAILED` and `EXPORT_FAILED` lose their `%s`, and the places that pass `getMessage()` log the exception instead. `GlobalExceptionHandler.handleHttpMessageNotReadable` returns Jackson's text today and does not log it.
- **Rule 40:** `StatisticService` already builds the periods in order, so only `MONTH_PATTERN`, `DAY_PATTERN`, the titles and the sheet name have to change.

## Done when

### A. UTC time

- [x] The time tests give the same results when the JVM runs in UTC and in Vietnam time.
- [x] No entity or response has a `LocalDateTime` any more.
- [x] The app works on an old database with `timestamp` columns, and on a new one created by Hibernate.
- [x] Every point in time in a response ends in `Z`, including realtime messages. Empty values are `null`.
- [x] A coupon with `start_time` `2027-02-01T00:00:00` is saved as `2027-01-31T17:00:00Z` with `timezone` `Asia/Ho_Chi_Minh` in the request, and also when only the account has it. The `timezone` of the request wins over the account's. Without both, it is saved as `2027-02-01T00:00:00Z`. The same goes for promotions.
- [x] `2027-02-01T00:00` gives the same result as `2027-02-01T00:00:00`, both in a body and in a URL.
- [x] Each wrong value in rule 7 returns `bad_request` and saves nothing, both in a body and in a URL.
- [x] Coupons and promotions are right in their first and last second. An order expires after exactly 15 minutes.
- [x] An order at `2027-01-31T23:00:00Z` is on 1 February for a caller with `Asia/Ho_Chi_Minh`, and on 31 January for a caller without a time zone. The result is the same on both column types, for admins and instructors, and in the Excel file.
- [x] An order at `2027-01-31T17:00:00Z` counts for February in the statistics, the balance and the payout of an instructor in Vietnam, and for January in all three for an instructor in New York. Both are right in the same list of an admin.
- [x] The payout of January returns `bad_request` at `2027-02-01T11:59:59Z` and works at `2027-02-01T12:00:00Z`.
- [x] After an instructor changes the time zone, an earning that was already paid is not paid again, and an unpaid one is in a later payout. When the total changes between the list and the payout, the response is `payout_amount_changed`.
- [x] `Asia/Saigon` gives the same result as `Asia/Ho_Chi_Minh`. `+07:00`, `GMT+7`, `SystemV/PST8`, `abc` and an empty string return `bad_request`, in a request and in a profile update.
- [x] A new and an existing account have `timezone` `null`. A student, an instructor and an admin can each change `timezone` and `language` with their profile update. Without these fields, or with null, the saved values stay. Saved coupons do not move.
- [x] A student without a last name can save `timezone` with only `id` and `timezone`. Missing or null names keep the saved ones.
- [x] `GET /api/v1/admin/users/{id}` returns `timezone` and `language`. `GET /api/v1/users/{id}` does not.
- [x] A student cannot change another student, and an instructor cannot change another staff user, as today. An admin can.
- [x] In `America/New_York`, `2027-03-14T02:30:00` is saved as `2027-03-14T07:30:00Z`, and `2027-11-07T01:30:00` as `2027-11-07T05:30:00Z`.
- [x] On the days when `America/New_York` changes its clocks (23 and 25 hours), no order is lost or counted twice.
- [x] The order list filters correctly with both `from` and `to`, only one of them, or none. With `to` at 23:59:59, an order at 23:59:59.5 is in the list and one at 00:00:00 is not, the same as in the revenue per course. `from` after `to` returns `bad_request`.
- [x] `vnp_CreateDate`, `vnp_ExpireDate` and the times in VNPay queries are Vietnam time. Times from VNPay and SePay are saved as the right moment.
- [x] An admin can approve a course with the `content_updated_at` they just received. A course edited since then gives `course_content_changed`.
- [x] A course with lectures of 125 and 205 seconds returns `total_duration_course` `330` on the detail page, in the search, the cart, my courses and the best sellers. A course without videos has `0`. A course that was just created has `null`.
- [x] The best sellers, the course search and the courses of a category are still right while Redis holds the old text.
- [x] An answer from 31 December still comes before one from 2 January of the next year.

### B. Language

- [x] Each example in rule 21 gives the right language, including a malformed header.
- [x] Every `ErrorCode` and every validation key has a Vietnamese text with the same number of arguments as the English one. A test checks this, so new codes are not forgotten.
- [x] Business errors, validation, not logged in, no permission and too many requests all follow `Accept-Language`. The error codes are the same in both languages.
- [x] Each kind of words in rule 23 is translated. Id 1234 is shown as `1234`.
- [x] Without `Accept-Language`, every text is the same as before, except those in rule 24.
- [x] Each case in rule 24 gives its text in both languages, without any text from Jackson, the mail server or the storage. The detail is in the log.
- [x] An account with `vi` and one with `en` get the texts of rule 40, in the API and in both Excel files, also when `Accept-Language` says something else. After a change of `language`, the next file is in the new language without a new login. The numbers are the same.
- [x] VNPay's IPN and SePay's webhook return the same with every `Accept-Language`.
- [x] Each row of the table in rule 29 gives the right `language`. A login with another header does not change it.
- [x] A student and a staff user with the same email change their language and time zone without affecting each other.
- [x] A `language` that is `fr` or an empty string returns `bad_request`, and the names in the same request are not saved either.
- [x] A profile update without `language` and `timezone`, at the same time as one that changes them, keeps the change.
- [x] All 9 kinds of emails exist in Vietnamese and English, with the right accents in the subject and the text. Two admins with different languages get two different emails.
- [x] When the language changes before an email is sent, the email uses the new one.

### Configuration

- [x] The app works without `APP_DEFAULT_LANGUAGE`.
- [x] With `APP_DEFAULT_LANGUAGE=fr`, the app does not start, and the log names the setting.
- [x] The `language` column is created by itself on an old database, and existing accounts have `en`.
- [x] With `APP_DEFAULT_LANGUAGE=vi`, a request without the header gets errors in Vietnamese.

## Impact on existing work

- **Part A breaks the current client,** because every time field and `total_duration_course` change their format, and requests no longer accept the old one. The client has to change together with the deployment. This is the only part that needs coordination.
- **Old test data can be shown 7 hours off,** because Vietnam times saved before are now read as UTC. New data is right. For clean data, create the database again.
- **Payout months move from Vietnam time to the time zone of the instructor.** Until an instructor saves one, their month is in UTC, so an order before 07:00 on the 1st in Vietnam counts in the month before. Nothing is lost or counted twice.
- **The client has to save the time zone once,** with the profile update after a login that returns `timezone` `null`. It gets the value from `Intl.DateTimeFormat().resolvedOptions().timeZone`. Until then, everything counts as UTC.
- **`date` is gone from the order list for admins.** For one day, the client sends `from=2027-02-01T00:00:00` and `to=2027-02-01T23:59:59`.
- **Part B does not break clients,** but Vietnamese browsers usually send `Accept-Language: vi` by themselves, so errors switch to Vietnamese right after the deployment. A client that compares `message` has to compare the code in `data` instead.
- **Emails to existing accounts stay in English** until that person changes their language. Their statistics and Excel files change from Vietnamese to English, because they have `en`.

## Changes to spec 016

Spec 016 is already coded, so these are changes to existing code and its tests. Everything else of spec 016 stays the same.

| In spec 016 | Change to |
|---|---|
| The time columns of the `video` table, and `orders.completed_at` | `Instant` in the code, with UTC values. The columns that its scripts created keep `timestamp(6)`, see "Data" |
| Rule 29: Vietnam time, same month as the payouts | The time zone of the caller (rule 11). For an instructor it is still the same month as their payouts (rule 12) |
| Rules 34 and 43, "Don't rename the labels", and the example with `Th 1` | Labels, Excel titles and the sheet name follow the current `language` of the account (rule 40) |
| The criterion about 23:58 on 31 January and 00:01 on 1 February | The same times, for a caller with `Asia/Ho_Chi_Minh` |
| Rule 35: `from` and `to` as `yyyy-MM-dd HH:mm:ss` | Local times as in rule 6, in the time zone of the caller. `to` still includes that whole second |
| Rule 46: uses `PATTERN_REQUEST` | Uses the check of rule 7 |
| `completed_at` and `earned_at` come from one call of `VietnamClock` | One call of the new source of time |
| Its new error codes and validation messages | Also in Vietnamese |

## Settled questions

- **Which requests use a time zone?** All requests with times that people enter. It comes from the request or the account, and the server converts to UTC (rules 6 to 11), as thuan asked on 2026-12-28. This replaces the earlier choice to send only UTC and to save no time zone.
- **In which language are the statistics, the Excel files and technical errors?** In the person's language (rules 24 and 40), as thuan asked on 2026-12-28.
- **In which time are payout months split?** In the time zone of each instructor (rule 12), chosen by thuan on 2026-12-28. This replaces the earlier choice of UTC, so an instructor's statistics and payouts always match.
- **Do staff created by an admin start with `en`?** Yes (rule 29). They can change it after logging in.

thuan answered these on 2026-12-28, after the check against the code:

- **Does the student profile update need the names?** No. A missing name keeps the saved one (rule 18).
- **What does `to` include?** The whole last second, in the order list and in the revenue per course. Fractions of a second are refused (rules 7 and 10).
- **Is a time without seconds valid?** Yes, `2027-02-01T00:00` means `:00` (rule 6).
- **Can an admin see the time zone and language of a staff user?** Yes, in `GET /api/v1/admin/users/{id}` (rule 19).

## Known risks, not covered

- **An admin's monthly statistics and the payouts can still differ by a few orders,** when the admin and an instructor have different time zones. This is left as it is: payouts are not calculated from the admin's statistics, so no amount is wrong. When both are in Vietnam, there is no difference.
- **The statistics of past months move a little** when someone changes their time zone. After that, the month of a payout that was already made can differ from them.
- **Having no script is only right for test data.** If there is real data before the deployment, it needs a conversion.
- **Errors and emails can be in different languages,** when the browser and the account's `language` differ. A client can avoid this by sending `Accept-Language` from `user.language`.
