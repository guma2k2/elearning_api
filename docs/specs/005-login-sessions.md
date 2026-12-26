# 005: Accounts can see their logged-in devices and log each one out

**Status:** Approved on 2026-12-26
**Module:** `identity`, with changes in `common/security`

| API | Endpoint | Changes |
|---|---|---|
| List sessions (new) | `GET /api/v1/sessions` | Nothing |
| Log out one device (new) | `DELETE /api/v1/sessions/{id}` | Ends one session |
| Log out the other devices (new) | `DELETE /api/v1/sessions` | Ends every session except the current one |
| Log out (existing) | `/api/v1/auth/logout` | Now ends the current session on the server |

## Context

A login returns one JWT that is valid for 15 days. The server keeps no record of it.

- **Students:** the token carries a stamp built from `student.id` and `student.token_version`. Changing the email or password raises the version, which ends every login at once. There is no way to end only one.
- **Staff (instructors and admins):** the token has no stamp. Changing a staff password does not end existing logins.
- **Logout** does nothing on the server. A copied token keeps working after the user logs out.
- **Nobody can see** where their account is logged in.
- **The website calls the API from its own Next.js server** and does not pass on the browser's user agent or IP address. Without a change there, every session would look the same.

Every request with a token already loads the account from PostgreSQL.

## Decisions

- Each login is stored as a session in PostgreSQL. The token names its session, and every request checks it.
- Students and staff use the same table and the same endpoints.
- Sessions replace `token_version`, which is removed.
- Redis is not used. It has no persistence and evicts keys when it is full, which would log people out at random, and the application is meant to keep working without it.
- The website forwards the browser's user agent and IP address. The website and the API run in the same private network, so the API trusts forwarded addresses only from private addresses.
- Deactivating an account ends its sessions, so a stolen session does not come back when the account is activated.
- The number of sessions per account is not limited.
- The API returns the raw user agent. The website turns it into a name such as "Chrome on Windows".

## Terms

- **Account:** a student or a staff user. The two have separate ids, so student 5 and user 5 are different accounts.
- **Session:** one login. Two browsers on one computer are two sessions.
- **Active session:** not ended and not expired.
- **Current session:** the session named by the token of the request.
- **Ending a session:** marking it as revoked. Its token stops working from the next request.

## Do

- Create a session at every successful login: password, Google and GitHub.
- Reject a token whose session is not active or belongs to another account.
- Let every account list its own active sessions and end them.
- End sessions on the server at logout and after the credential and status changes listed below.
- Delete expired sessions regularly.
- Remove `token_version`, the token stamp and the code that only serves them.

## Don't

- Don't add refresh tokens or change the 15-day lifetime.
- Don't store sessions in Redis or cache them.
- Don't add dependencies to `pom.xml`.
- Don't store the token itself, and never return it from the session endpoints.
- Don't read `X-Forwarded-For` in the code. Anyone can send that header, so only the server configuration decides when to trust it.
- Don't let admins see or end the sessions of other accounts through these endpoints.
- Don't change the format of existing login, password and email responses.
- Don't update `docs/system-design` yet.

## Rules

**Sessions and tokens**

1. A session belongs to exactly one account, either a student or a staff user. The database enforces this.
2. A session stores a random id, its account, the user agent, the IP address, and when it was created, last used, expires and was revoked. The user agent and IP address are those of the login and never change. A user agent longer than 255 characters is cut. A missing one is allowed.
3. The token carries the session id. The token and its session expire at the same time, 15 days after login. Using a session does not extend it.
4. A token is accepted only if its session is active and belongs to the account the token was issued to. Both the account type and the id must match, not only the email.
5. Any other token returns `invalid_token`. This includes a token without a session id.
6. The last-used time is updated at most once every 5 minutes per session.
7. Registration creates no session and returns no token, as today.

**Seeing and ending sessions**

8. Students, instructors and admins can use the session endpoints, always for their own account only. Callers who are not logged in get `unauthenticated`.
9. The list contains only active sessions, last used first. Each entry has `id`, `user_agent`, `ip_address`, `created_at`, `last_seen_at`, `expires_at` and `current`. Exactly one entry is current.
10. Ending another account's session, an unknown one, one that is no longer active or an id in the wrong format returns the same new error, `session_not_found`. Nothing changes.
11. An account can end its current session by id. This has the same effect as logging out.
12. Ending the other sessions keeps the current one. It returns success even if there are no others.
13. Logout ends only the current session. It returns the same success response as today, also when the token is missing, malformed, expired or already ended.

**Student credential changes**

14. A student email or password change ends all of the student's sessions, creates a new one and returns its token. The student stays logged in on that device only.
15. A forgot-password reset ends all of the student's sessions and returns no token.
16. The new email or password and the ended sessions are saved together. If one fails, neither is saved.
17. A profile update, an unconfirmed email change, a failed change and the password generated for the welcome email end no sessions, as in spec 001.

**Staff credential changes**

18. When staff change their own password, their current session stays and their other sessions end.
19. When an admin changes another staff user's password, all sessions of that user end.
20. A staff email change ends all sessions of that user, also when their password changes in the same update. Their tokens already stop working today, because a token names the email.
21. A staff update that does not set a new password, change the email or deactivate the account ends no sessions. A new role applies from the next request, as today.

**Account status**

22. Deactivating a student or staff user ends all of their sessions, saved together with the new status. This applies to the status endpoints and to the staff update. Activating the account does not bring them back, so the person logs in again.
23. Deleting a staff user also deletes their sessions.

**Overlapping requests**

24. A login that overlaps a password change, password reset, email change or deactivation never leaves an active session that was opened with the old credentials or before the deactivation. Such a login fails, with `auth_error` or `account_disabled`, or its session is ended by the change. A first Google or GitHub login that overlaps the creation of the welcome email password succeeds.
25. No database transaction stays open during a call to Google or GitHub.

**Clean-up**

26. Expired sessions are deleted once a day. Revoked sessions are deleted when they expire.

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.

## Notes for the plan

- `common` must not depend on `identity`. The token filter is in `common/security`, so it needs an interface there that `identity` implements.
- The session endpoints must not be under `/api/v1/auth/**`, because everything there is open to callers who are not logged in.
- Spring Security's logout filter runs before `JWTAuthenticationFilter`, so there is no logged-in account yet when a logout is handled. The session has to be found from the token.
- For rule 2, `server.forward-headers-strategy: native` makes Tomcat trust forwarded headers from private addresses only. `getRemoteAddr()` then returns the browser's address, also for the `auth-ip` rate limit, which all website users share today.
- For rule 10, an id that is not a valid UUID currently ends in `internal_error`, because `GlobalExceptionHandler` has no handler for it.
- For rule 24, lock the account row while the session is created, and check that its email and active status have not changed since the login was verified. Check the password hash only for password logins. The welcome email password is generated in the background right after a first Google or GitHub login, so checking the hash there would make new students fail at random.
- `UserServiceImpl.update` reads the staff user without a lock and writes the whole row. Two overlapping updates can restore an old password, email or active status after the sessions were ended. It must lock the row, as the student changes already do.
- For rule 23, a foreign key without `ON DELETE CASCADE` would make deleting a staff user fail.
- `ddl-auto: update` creates the new table but never drops a column. Add `docs/sql/drop_student_token_version.sql`, written like `drop_classroom_tables.sql`. It is run by hand, only after the new version is deployed.

## Done when

**Login and tokens**

- [ ] Logging in with a password, Google and GitHub each creates one session, and the token works.
- [ ] A token whose session is revoked, expired or missing returns `status` `"401"` and `data` `"invalid_token"`.
- [ ] A token without a session id returns `invalid_token`, for students and for staff.
- [ ] A token fails when its session belongs to another account, also when that account has the same email or the same numeric id.
- [ ] Two requests within 5 minutes update the last-used time once.
- [ ] A login forwarded from a private address stores the browser's IP address. A forwarded address sent from a public address is ignored.
- [ ] A login without a user agent works, and one longer than 255 characters is cut.

**Seeing and ending sessions**

- [ ] A student and an instructor logged in on two devices each see two sessions, with the right one marked as current.
- [ ] The list never contains a token, an ended or expired session, or another account's session.
- [ ] After one device is logged out, its token returns `invalid_token` and the other device keeps working.
- [ ] After logging out the other devices, only the current token works.
- [ ] Another account's session id, an unknown id and an id in the wrong format all return `session_not_found`, with the same message, and nothing changes.
- [ ] After logout, the token returns `invalid_token`. Other devices keep working.
- [ ] Logout without a token and with an expired token both succeed.
- [ ] The three session endpoints without a token return `status` `"401"` and `data` `"unauthenticated"`.

**Credential changes**

- [ ] After a student email or password change, all older tokens fail and the returned token works.
- [ ] After a forgot-password reset, all older tokens fail.
- [ ] A student who has just signed up with Google or GitHub stays logged in after the welcome email password is generated.
- [ ] After staff change their own password, the current token works and their other tokens fail.
- [ ] After an admin changes another staff user's password, all tokens of that user fail and the admin's token works.
- [ ] After a staff email change, all tokens of that user fail, also when the password changed in the same update.
- [ ] Updating a staff user's name or role ends no sessions.

**Account status**

- [ ] After a student or staff user is deactivated, their tokens fail, and still fail after the account is activated. A new login works.
- [ ] Deactivating a staff user through the staff update has the same effect as the status endpoint.
- [ ] A staff user with sessions and no courses can be deleted.

**Concurrency** (tested on PostgreSQL)

- [ ] A login with the old password that overlaps a password change leaves no active session opened with the old password.
- [ ] A login that overlaps a deactivation leaves no session that works after the account is activated.
- [ ] A first Google or GitHub login succeeds when the welcome email password is generated before the session is created.
- [ ] A staff name update that overlaps a password change of the same user does not restore the old password.
- [ ] Ending the same session twice at once never returns `internal_error`.

**Clean-up**

- [ ] The daily job deletes expired sessions and keeps active ones.
- [ ] No code refers to `token_version` or the token stamp.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **Everyone logs in once more** after the release, students and staff. This replaces rule 25 of spec 001, which kept staff tokens working. Add a note there.
- **Database:** one new table. `student.token_version` stays until the SQL script is run. It has a default value, so new students can still be saved.
- **Performance:** each request with a token reads one more row by primary key.
- **Tests:** `JWTAuthenticationFilterTest` and the tests that check the token stamp must change to sessions. This is an intended behavior change, not a weakened test.
- **Website (`elearning_ui`):**
  - Its login, social login and general proxy routes must forward the browser's user agent and IP address. It must take the IP address from the proxy in front of it, not from a header the browser can set. Until this is released, new sessions show the website's own server.
  - Its logout route only deletes the cookies today. It must call `/api/v1/auth/logout` with the token first.
  - It needs a page that lists the devices. A device that was logged out notices on its next request.
- **Admins:** deactivating and then activating an account logs it out everywhere. Undoing a mistaken deactivation no longer restores its logins.
- **Documentation:** `docs/system-design/frontend-integration.md` will be wrong until a later change. It says that a token stays valid after logout.

## Open questions

None.

## Known risks, not covered

- **IP address depends on the deployment.** If the website and the API stop sharing a private network, the forwarded address is no longer trusted, and all sessions show the website's address.
- **Device names are not proof.** The user agent is sent by the client and can be faked.
- **A stolen token works until its session is ended.** The owner has to notice it in the list, or change their password.
- **A stolen token can also end the owner's sessions,** because the session endpoints do not ask for the password.
- **Staff can change their own password and email without the current password.** Someone with a stolen staff token can set a new password, stay logged in and end all the owner's sessions in one request. A later spec must require the current password for both changes when staff update their own account.
