# 001: Student can only update their own profile

**Status:** Approved on 2026-12-25
**Module:** `identity`

| API | Endpoint | Changes |
|---|---|---|
| Profile (existing) | `PUT /api/v1/students/profile` | Names, gender, date of birth, photo |
| Email, request (new) | `POST /api/v1/students/email/change-request` (proposed path) | Nothing yet, sends the codes |
| Email, confirm (new) | `PUT /api/v1/students/email` (proposed path) | Email only |
| Password (new) | `PUT /api/v1/students/password` (proposed path) | Password only |
| Forgot-password reset (existing) | `PUT /api/v1/auth/password` | Also ends old logins |

## Context

The profile endpoint takes the student `id` from the request body. In the last commit, any logged-in account can change any student's profile, including email and password. An ownership check exists in the working tree but is not committed.

Email and password are sensitive, so each gets its own API instead of being part of a profile update.

Email changes have an extra problem. Tokens identify an account by email and last 15 days. If a student changes their email and someone else registers the old one, the first student's old token logs in as the new owner.

## Do

- Let a student change only their own profile, email and password.
- Keep `id` in the profile request and check that it belongs to the logged-in student.
- Remove `email` and `password` from the profile request.
- Add an email change in two steps, request and confirm, with a code sent to both the current and the new address.
- Add one API to change the password.
- End old logins after an email change, a password change or a forgot-password reset.

## Don't

- Don't update `docs/system-design` yet. Those documents will describe the old behavior until a later change.
- Don't change the profile response. It still includes `email`.
- Don't change the admin student endpoints.
- Don't change the forgot-password flow, except that a reset ends old logins.
- Don't reuse the student's existing verification code for email changes. Registration and forgot-password use it.
- Don't add a version column or conflict error.
- Don't fix the race between a profile save and an admin deactivation yet (see Known risks). If the fix for rule 6 also covers it, that is fine.

## Rules

**All student endpoints**
1. The owner is the student whose email matches the logged-in account. The token decides this, never the request body.
2. Only students can use these endpoints. Instructors and admins get `unauthorized`, with no admin override.

**Profile**

3. If `id` belongs to another student or does not exist, return the same `unauthorized` error and change nothing. This endpoint no longer returns `user_not_found`.
4. A request that contains `email` or `password`, even an empty string, is rejected with `bad_request`. Nothing is saved. A `null` value counts as not sent.
5. When the same student saves twice at once, the last save wins.
6. A profile save that overlaps an email change, password change or password reset never restores the old email, password or logins. The same goes for sending a verification code, verifying one and generating the welcome email password.

**Email**

7. Neither request has an `id`. They always apply to the logged-in student.
8. The change request takes the new email and sends one code to the current address and a different one to the new address. The email does not change yet.
9. Confirming takes both codes in one request. The email changes only if both are correct.
10. Codes follow the limits of the existing verification codes: they are stored in Redis, expire after 15 minutes, and sending and checking them is rate limited. An expired code counts as a wrong one.
11. A new change request cancels the previous one. Codes work for one change only, and only for the student and new email they were sent for.
12. Emails are compared exactly. One that differs only in upper or lower case counts as changed, so `An@example.com` to `an@example.com` is a real change.
13. An email used by another student or by a staff account returns `user_email_duplicated`, as in registration. This is checked on request and again on confirm. A new email identical to the current one returns `bad_request`.
14. The current password is not required.
15. If two students confirm the same email at once, one succeeds and the other gets `user_email_duplicated`.

**Password**

16. The request has no `id`. It always applies to the logged-in student.
17. The request must include the current password. If it is wrong or missing, nothing changes. This includes students who joined with Google or GitHub: their welcome email contains a generated password. If they no longer have it, they use forgot-password.
18. A wrong current password returns a new error code, `current_password_incorrect`, with `status` `"400"`.
19. Attempts are limited per student with the same limit as login (currently 10 per 15 minutes), but counted separately so they cannot block login. Over the limit, the response is `too_many_requests`, even if the current password is correct. A successful change resets the count.
20. The new password must have at least 6 characters, checked on the server.
21. The new password is stored hashed and never returned.

**Existing logins**

22. After an email change, password change or forgot-password reset, every token issued to that student earlier stops working, on all devices.
23. A successful email or password change returns a new token, so the student stays logged in on the device that made the change. A forgot-password reset returns no token, as today.
24. A profile update, an unconfirmed email change request or a failed change ends no logins. Neither does the password generated for the welcome email after a Google or GitHub sign-up.
25. Student tokens issued before this feature is released stop working, so every student logs in once more. Staff tokens keep working.
    > **Replaced by spec 005:** after the release of login sessions, staff tokens issued earlier stop working too.

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.

## Done when

**Access, for each `/api/v1/students` endpoint**
- [ ] An instructor and an admin each get `status` `"403"` and `data` `"unauthorized"`, and nothing changes.
- [ ] A request without a token returns `status` `"401"`, and nothing changes.

**Profile**
- [ ] A student sending their own `id` can update first name, last name, gender, date of birth and photo, and gets the updated profile with `status` `"200"`.
- [ ] Another student's `id` and an unknown `id` both return `status` `"403"` and `data` `"unauthorized"`, with the same message, and no student changes.
- [ ] A request that contains `email` or `password` returns `bad_request`, and no field changes, including the names.
- [ ] The student's existing token still works after a profile update.

**Email**
- [ ] A change request sends a different code to each address and leaves the email unchanged.
- [ ] Confirming with both correct codes changes the email, and only the student's own record changes.
- [ ] If either code is wrong, the response is `invalid_code` and the email does not change.
- [ ] After 15 minutes, the response is `invalid_code` and the email does not change.
- [ ] Codes that were already used, replaced by a newer request or sent to another student return `invalid_code`.
- [ ] Too many change requests or wrong codes return `too_many_requests`.
- [ ] An email change code cannot be used for registration or forgot-password, and their codes cannot confirm an email change.
- [ ] A change of upper or lower case only is saved as a new email.
- [ ] An email used by another student or a staff account returns `user_email_duplicated` on request, and also on confirm if it was taken in between. Nothing changes.
- [ ] An invalid, blank, missing or unchanged email returns `bad_request`, and nothing changes.

**Password**
- [ ] With the correct current password, the student can log in with the new password and not with the old one.
- [ ] A wrong current password returns `current_password_incorrect`, and nothing changes.
- [ ] Too many wrong current passwords return `too_many_requests`, and nothing changes. Another student's attempts are not affected.
- [ ] A missing current password returns `bad_request`, and nothing changes.
- [ ] A new password that is missing, blank or shorter than 6 characters returns `bad_request`, and nothing changes.
- [ ] A student who joined with Google or GitHub can change their password using the one from the welcome email.
- [ ] No other student's password changes.

**Existing logins**
- [ ] After an email change, a password change and a forgot-password reset, tokens issued earlier on any device return `status` `"401"` and `data` `"invalid_token"`.
- [ ] After an email change, an old token still fails when someone else registers the old email.
- [ ] The token returned by an email or password change works right away, and so does one from a new login.
- [ ] A change request without confirmation, a wrong code or a wrong current password leaves existing tokens working.
- [ ] A student who has just signed up with Google or GitHub stays logged in after the welcome email password is generated.
- [ ] Other students' and staff tokens keep working.
- [ ] A student token issued before the release returns `invalid_token`; a staff token issued before it still works.

**Concurrency**
- [ ] Two simultaneous saves of the same profile both succeed, and the stored profile matches the last one saved.
- [ ] A profile save that overlaps an email change, password change or password reset keeps the new email and password, and old tokens stay unusable.
- [ ] Sending a code, verifying a code or generating the welcome password while an email or password change is saved does not restore the old values.
- [ ] Two students confirming the same email at once get one success and one `user_email_duplicated`, never `internal_error`.

**Finish**
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- `StudentServiceTest` and `StudentControllerTest` send email and password in the profile request. Those tests must change or move to the new APIs. This is an intended behavior change, not a weakened test.
- A student who has lost access to their current mailbox cannot change their email themselves.
- The server only checks that a token is valid, unexpired and belongs to an active account. It needs a way to tell which tokens were issued before a change. The plan decides how.
- The frontend needs an email change screen with two code fields.
- The frontend must stop sending `email` and `password` to the profile API and call the new APIs. Until it does, every profile save that contains either field fails, so both sides must be released together.
- The frontend must replace its stored token with the one returned by an email or password change.

## Open questions

None.

## Known risks, not covered

- **Deactivation race:** a student saving their profile at the moment an admin deactivates them can become active again. Deferred by decision.
- **Profile validation:** the server does not run the field validation declared on the profile request. Blank names are accepted, and an invalid gender or date returns `internal_error`.
