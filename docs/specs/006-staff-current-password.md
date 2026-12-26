# 006: Staff must give their current password to change their own password or email

**Status:** Approved on 2026-12-26
**Module:** `identity`

| API | Endpoint | Changes |
|---|---|---|
| Own password (new) | `PUT /api/v1/admin/users/password` (proposed path) | Password only |
| Own email (new) | `PUT /api/v1/admin/users/email` (proposed path) | Email only |
| Staff update (existing) | `PUT /api/v1/admin/users/{id}` | No longer changes the caller's own password or email |

## Context

Staff (instructors and admins) change their own password and email through the staff update, which does not ask for the current password. Someone with a stolen staff token can set a new password or email and take over the account.

Students already have separate endpoints (spec 001). Their password change asks for the current password.

Spec 005 (login sessions) lets staff stay logged in after changing their own password. That makes this gap worse, and spec 005 leaves it to a later spec. This is that spec.

## Decisions

- Staff get two endpoints of their own, one for the password and one for the email.
- For the caller's own account, the staff update refuses a new password or a different email. It accepts an unchanged email and an empty password, so the current website can still save names and photos.
- An admin who changes another staff user's account does not enter a password, as today.
- The new password needs at least 6 characters, only when staff change their own.
- The new email must not be used by a student or by another staff user.
- Both endpoints share one attempt limit, because both check the same password.

## Terms

- **Staff user:** an instructor or admin, stored in the `user` table.
- **Own account:** the staff user has the same id as the logged-in account.

## Do

- Add the two endpoints. Both require the current password.
- Refuse a new password or a different email for the own account in the staff update.
- Limit how often the current password can be tried.
- Keep overlapping changes to one staff user from undoing each other.

## Don't

- Don't change what admins can do to other staff users.
- Don't send verification codes for a staff email change.
- Don't add a forgot-password flow for staff.
- Don't change the student endpoints, the login or the staff creation.
- Don't change the format of the staff update's request or response.
- Don't add error codes or dependencies.
- Don't log or return any password.
- Don't update `docs/system-design` yet.

## Rules

**Both new endpoints**

1. Only instructors and admins can use them. Students get `unauthorized`, and callers who are not logged in get `unauthenticated`.
2. The request has no `id`. The change always applies to the logged-in staff user.
3. The request must include `current_password`. If it is missing or blank, the response is `bad_request`.
4. If the current password is wrong, the response is `current_password_incorrect` and nothing changes.
5. Attempts are limited per staff user, with the same limit as login (currently 10 per 15 minutes). Password and email changes count together. They are counted separately from login and from students, so they cannot block a login.
6. Over the limit, the response is `too_many_requests`, even if the current password is correct. A successful change resets the count. A request with a missing or invalid field does not count.
7. The current password is checked before the new email. Without it, nobody learns whether an email is in use.
8. Success returns `status` `"204"` without data, and no new token.

**Password**

9. `new_password` must not be blank and must have at least 6 characters. Otherwise the response is `bad_request`.
10. The new password is stored hashed. The email and all other fields stay the same.

**Email**

11. `new_email` must be a valid email of at most 50 characters. Otherwise the response is `bad_request`.
12. Emails are compared exactly, as in spec 001. A change of upper or lower case only is a real change. An email identical to the current one returns `bad_request`.
13. An email used by a student or by another staff user returns `user_email_duplicated`.
14. The email changes at once, without a code.
15. If two staff users change to the same email at once, one succeeds and the other gets `user_email_duplicated`.

**Staff update, own account**

16. A new password, or an email that differs from the current one, returns `bad_request`. Nothing is saved, including the names. This also applies to admins.
17. A missing, `null`, empty or blank password counts as not sent. A missing or `null` email counts as not sent and keeps the current email. An email identical to the current one is accepted.
18. Whether an account is the caller's own is decided by its id, never by its email. An admin whose email changes while the request is running must not be treated as someone editing another user.
19. Everything else works as today, including the names, the photo and the fields only admins can change.

**Staff update, another account**

20. An admin can set another staff user's password and email without a current password, as today. An instructor gets `unauthorized`.

**Existing logins**

21. After a password change, the staff user stays logged in on the device that made it. After an email change, their tokens stop working and they log in again with the new email, as today.
22. Once spec 005 is released, a password change through the new endpoint also ends the staff user's other sessions (its rule 18), and an email change ends all of them (its rule 20).
23. A refused change ends no logins.

**Overlapping requests**

24. A staff update, a status change, a password change and an email change that overlap for one staff user never undo each other. The exception is a value that an admin's update itself contains, such as another user's email or active status: there the last save wins, as today.
25. When one staff user sends two password changes at once with the same current password, one succeeds and the other gets `current_password_incorrect`.

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.

## Notes for the plan

- `SecurityFilterChainConfig` already allows `PUT /api/v1/admin/users/*` for instructors and admins. That pattern also covers the two proposed paths. `/api/v1/users/*` is for admins only, so it does not fit.
- `StudentAccountService` and `StudentCredentialService` show the pattern to follow: count the attempt before the transaction starts, lock the row and check the password inside it, and reset the count afterwards. This keeps Redis calls out of the transaction.
- For rule 5, count by staff user id. An email change would otherwise start a new count.
- For rule 13, `UserServiceImpl.update` checks only the `user` table. `EmailChangeService` checks both tables.
- For rule 15, the unique constraint raises an error when the row is written. Without handling it ends in `internal_error`. `EmailChangeService.confirm` shows how to convert it.
- For rule 16, `UserServiceImpl.update` checks for a duplicate email before anything else. For the own account, a different email must return `bad_request`, also when it is already in use.
- For rule 24, `UserServiceImpl.update` reads the row without a lock and writes all of it. It must lock the row. Spec 005 needs the same fix, so whichever is implemented first adds it.

## Done when

**Access, for both new endpoints**

- [ ] An instructor and an admin can each change their own password and email.
- [ ] A student gets `status` `"403"` and `data` `"unauthorized"`, and nothing changes.
- [ ] A request without a token returns `status` `"401"` and `data` `"unauthenticated"`, and nothing changes.

**Current password, for both new endpoints**

- [ ] A wrong current password returns `status` `"400"` and `data` `"current_password_incorrect"`, and nothing changes.
- [ ] A missing, empty or blank current password returns `bad_request`, and nothing changes. It uses up no attempt.
- [ ] With the default limit, the 11th of 11 wrong attempts sent right after each other returns `too_many_requests`, also when password and email attempts are mixed. The correct password is then refused too, and nothing changes.
- [ ] After the limit is reached, the staff user can still log in, and other staff users can still change their password.
- [ ] A successful change resets the count.
- [ ] A wrong current password with an email that is already in use returns `current_password_incorrect`.

**Password**

- [ ] After a change, login works with the new password and fails with the old one. The token that made the change still works.
- [ ] A new password that is missing, blank or shorter than 6 characters returns `bad_request`, and nothing changes.
- [ ] No other field and no other staff user changes.

**Email**

- [ ] After a change, login works with the new email and fails with the old one. The old token returns `invalid_token`.
- [ ] An email used by a student or by another staff user returns `user_email_duplicated`, and nothing changes.
- [ ] A missing, blank, invalid, unchanged or longer than 50 characters email returns `bad_request`, and nothing changes.
- [ ] A change of upper or lower case only is saved.

**Staff update**

- [ ] For the own account, a new password returns `bad_request`, for an instructor and for an admin. Nothing changes, including the names.
- [ ] For the own account, a different email returns `bad_request`, also when that email is already in use. Nothing changes, including the names.
- [ ] For the own account, names and photo are saved when the request has the unchanged email and an empty password, and when it has neither field. The email and password stay the same.
- [ ] An admin can still change another staff user's password and email without a current password.
- [ ] An instructor who updates another staff user still gets `unauthorized`.

**Concurrency** (tested on PostgreSQL)

- [ ] An own-account staff update that overlaps the user's password or email change does not restore the old password or email.
- [ ] An admin's edit of a staff user, sent without a password, does not restore the old password when it overlaps that user's password change.
- [ ] A password or email change that overlaps a deactivation leaves the user inactive.
- [ ] When an admin's email changes while their own staff update with a new password is waiting, the update still returns `bad_request`.
- [ ] Two password changes at once with the same current password give one success and one `current_password_incorrect`.
- [ ] Two staff users changing to the same email at once give one success and one `user_email_duplicated`, never `internal_error`.

**Finish**

- [ ] No password appears in the logs or in a response.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

If spec 005 is already released, also check:

- [ ] After a password change, the current token works and the user's other tokens fail.
- [ ] After an email change, all of the user's tokens fail.
- [ ] A refused change ends no session.

## Impact on existing work

- **Website (`elearning_ui`):**
  - The staff profile page has one form for everything. It needs separate password and email forms with a current password field. Until then, saving names and photos works, but changing the own password or email there returns `bad_request`.
  - The users page lets admins edit their own row. It must not offer password and email there.
  - After an email change, the website must log the user out, as the profile form does today.
- **Forgotten passwords:** staff have no forgot-password flow. Today, a logged-in staff user who forgot their password can still set a new one. After this change, they must ask an admin. If there is only one admin, nobody can reset their password in the application.
- **Tests:** the staff update tests in `UserServiceTest` log in with an email only. They need an account with an id, and the ones that change a password or email must edit another user. This is an intended behavior change, not a weakened test.
- **Spec 005:** its rules 18 and 20 will also apply to the new endpoints. Its last known risk is solved by this spec. The two specs can be implemented in either order.
- **Documentation:** `docs/system-design/frontend-integration.md` will be wrong until a later change. It says that instructors can change their own password and email through the staff update.

## Open questions

None. The two paths are proposals.

## Known risks, not covered

- **A stolen admin token can still take over accounts.** Admins change other accounts and create new admins without a password. A thief can create a second admin, log in with it and reset the first admin's password. So this spec stops an account takeover with a stolen instructor token, but not with a stolen admin token. Kept by decision.
- **Someone with a stolen token can use up the attempts,** so the owner cannot change their password or email for a while. An admin can still do it for them.
- **No limit while Redis is down.** The rate limiter then allows every request, as for login.
- **The new email is not verified.** A typing mistake becomes the login name until it is corrected.
- **A student and a staff user can still end up with the same email.** An admin edit or a new staff user is not checked against students. A student who takes the email at the same moment is not detected either, because the two are in different tables.
- **An admin edit of another user without an email removes that user's email.** This is an existing bug.
- **Passwords set by an admin have no minimum length.**
- **A new password longer than 72 bytes returns `internal_error`,** because BCrypt refuses it. Nothing changes. Student passwords have the same problem.
