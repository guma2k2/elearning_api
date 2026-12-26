# 007: Accounts can protect their login with Google Authenticator

**Status:** Approved on 2026-12-26
**Module:** `identity`, with two new rules in `common/ratelimit`, new codes in `common/exception` and one new email in `notification`
**Depends on:** spec 005 (login sessions), which is already on `dev`

| API | Endpoint (proposed paths) | Who |
|---|---|---|
| MFA status (new) | `GET /api/v1/mfa/totp` | Every logged-in account |
| Start setup (new) | `POST /api/v1/mfa/totp/setup` | Every logged-in account |
| Confirm setup (new) | `POST /api/v1/mfa/totp/confirm` | Every logged-in account |
| Turn off (new) | `POST /api/v1/mfa/totp/disable` | Every logged-in account |
| Finish login (new) | `POST /api/v1/auth/mfa/verify` | Not logged in, needs a challenge |
| Remove a staff user's MFA (new) | `DELETE /api/v1/admin/users/{id}/mfa` | Admins |
| Remove a student's MFA (new) | `DELETE /api/v1/admin/students/{id}/mfa` | Admins |
| Password login (existing) | `POST /api/v1/auth/login` | Can now return a challenge instead of a token |
| Google and GitHub login (existing) | `POST /api/v1/auth/outbound` and `POST /api/v1/auth/outbound/authentication` | Can now return a challenge instead of a token |
| Staff list and student list (existing) | `GET /api/v1/admin/users/paging` and `GET /api/v1/admin/students/paging` | Admins. Each entry now has `mfa_enabled` |

## Context

A password alone is enough to log in. Whoever learns it gets a 15-day session.

- **Students** log in with a password, Google or GitHub. A forgotten password is reset with a code sent by email. The reset ends all sessions and returns no token.
- **Staff (instructors and admins)** log in with a password only. Google and GitHub logins are refused for them. They have no forgot-password flow.
- **All logins** create their session in `LoginSessionService`.
- **Redis** already holds short-lived login data: verification codes, password reset tokens and pending email changes. It has no persistence and evicts keys when it is full.

## Decisions

- The only second factor is TOTP, the 6-digit codes of Google Authenticator and compatible apps.
- The TOTP fields are stored on `student` and `user`. There is no table for MFA methods.
- The login challenge is stored in Redis, not in PostgreSQL.
- There are no recovery codes in this version.
- MFA is optional for everyone, including admins. Without recovery codes, a single admin who loses their phone would otherwise be locked out.
- Admins can remove the MFA of another account. Without this, a lost phone means a lost account.
- Attempts are limited per account with the existing `RateLimiter`.
- When Redis is down, accounts with MFA cannot log in. Skipping the code would let in anyone who has the password.
- Turning MFA on ends the other sessions, because people often do it when they fear that someone knows their password.
- The setup asks for the password and expires after 15 minutes. Someone with only a stolen token could otherwise turn MFA on with their own phone and lock the owner out.
- The owner gets an email when MFA is turned on, so they notice if someone else did it.

## Terms

- **Account:** a student or a staff user, as in spec 005. Student 5 and user 5 are different accounts.
- **Secret:** the random key shared by the server and the authenticator app.
- **Code:** the 6 digits computed from the secret and the time. It changes every 30 seconds.
- **Time step:** the number of the 30-second period that a code belongs to.
- **MFA is on:** the account has a secret and has confirmed it with a code.
- **Challenge:** proof that the first login step succeeded. It is not a session and gives no access.

## Do

- Let every account turn MFA on and off for itself.
- Ask for a code at every login of an account with MFA on, before a session is created.
- Store the secret encrypted, with a key that is kept outside the database.
- Accept each code only once, and limit how often codes can be tried.
- Let admins remove the MFA of another account whose owner lost their phone.
- Show admins which accounts have MFA on.
- Send the owner an email when MFA is turned on.

## Don't

- Don't add recovery codes, login codes by email or SMS, passkeys or "remember this device".
- Don't create a session or return a token before the code is accepted.
- Don't skip the code when Redis, the encryption key or anything else fails. The login fails instead.
- Don't turn MFA off as a side effect of a password reset, password change, email change or status change.
- Don't store the secret in Redis, and don't log or return a secret, a code or a challenge id except where a rule says so.
- Don't use `JWT_SECRET` as the encryption key.
- Don't add dependencies to `pom.xml`.
- Don't change the login of accounts without MFA, apart from the new response fields in rule 11.
- Don't update `docs/system-design` yet.

## Rules

**Turning MFA on**

1. MFA is off for existing and new accounts, and optional for everyone, including admins.
2. Starting the setup requires `current_password`. If it is wrong, the response is `current_password_incorrect` and nothing changes.
3. The setup creates a new random secret and returns it as `secret` (Base32, for typing it in) and `otpauth_uri` (for a QR code). These values are returned only in this response.
4. MFA stays off until the account sends a correct `code` to the confirm endpoint. Until then, logins do not ask for a code.
5. A setup that is not confirmed within 15 minutes expires. Starting the setup again before confirming replaces the secret and starts a new 15 minutes. The old secret no longer works.
6. When MFA is confirmed, the current session stays and the account's other sessions end.
7. Starting or confirming a setup while MFA is on returns `mfa_already_enabled`. Confirming without a started setup, or after it expired, returns `mfa_not_enabled`. This is checked before the password and the code. Nothing changes.
8. The status endpoint returns only `enabled`, true or false. A setup that is not confirmed counts as false.

**Logging in, step 1**

9. The password, Google or GitHub is checked as today, with the same errors and limits.
10. If MFA is off, a session is created and the token is returned, as today.
11. If MFA is on, no session is created. The response is a success with `mfa_required` true, a `challenge_id`, and `token` and `user` null. In every other response with the same format, `mfa_required` is false and `challenge_id` is null. These are the other logins, the registration, and the student email and password changes.
12. A challenge is random, belongs to one account and expires after 5 minutes. An account can have several at once, for example on two devices.

**Logging in, step 2**

13. The verify request contains `challenge_id` and `code`. A correct code creates the session and returns the same response as a login without MFA. The session stores the user agent and IP address of this request.
14. An unknown, expired or used challenge returns `mfa_challenge_expired`. The person starts the login again.
15. A wrong code returns `invalid_code`. The challenge stays usable until it expires.
16. A challenge creates at most one session, also when two requests use it at once with different valid codes. The other request gets `mfa_challenge_expired`, or `invalid_code` if its code is older than the accepted one.
17. The challenge only replaces the password check. If the account's email changed or the account was deactivated since step 1, or if its password changed since a password login, the verify request fails with `auth_error` or `account_disabled`, as in rule 24 of spec 005. A staff user who was deleted since step 1 gets `auth_error`.
18. If MFA was turned off or removed since step 1, the response is `mfa_challenge_expired`. The person logs in again without a code.

**Codes**

19. Codes have 6 digits, use SHA-1 and change every 30 seconds. These are the defaults of Google Authenticator.
20. The code of the current time step is accepted, and those of the step before and after it, because phone clocks differ.
21. A code is accepted only if its time step is later than the last one accepted for the account. This applies to confirming, logging in and turning off together. A code that was already used returns `invalid_code` and counts as an attempt. So the code that confirmed the setup cannot be used to log in, and the person waits for the next one.
22. A `code` that is missing or not exactly 6 digits returns `bad_request`, and so does a missing or blank `current_password` or `challenge_id`. It does not count as an attempt.

**Attempt limits**

23. Codes sent to the verify endpoint are limited per account, not per challenge: 5 per 15 minutes. Someone who knows the password could otherwise get a new challenge for more attempts.
24. Setup, confirm and turn-off requests share a second limit per account, also 5 per 15 minutes. Because it is separate, a stolen token cannot block the owner's login.
25. Over the limit, the response is `too_many_requests`, even if the code is correct. A success resets that limit. Requests that get `bad_request`, `mfa_challenge_expired` for an unknown challenge, `mfa_already_enabled` or `mfa_not_enabled` do not count.

**Turning MFA off**

26. Turning MFA off requires `current_password` and `code`. The password is checked first. A wrong one returns `current_password_incorrect`, and a wrong code returns `invalid_code`. Nothing changes.
27. Turning it off deletes the secret and all other TOTP data. Sessions stay.
28. If MFA is not on, the response is `mfa_not_enabled`. This is checked before the password.

**Removal by an admin**

29. An admin can remove the MFA of a student or another staff user without a code. All sessions of that account end, saved together with the removal.
30. An admin cannot remove their own MFA this way. The response is `bad_request`. They turn it off with their password and a code.
31. An unknown id returns `user_not_found` or `student_not_found`. An account without MFA, or with a setup that is not confirmed, returns `mfa_not_enabled`, and its sessions stay.
32. Students and instructors get `unauthorized`. Callers who are not logged in get `unauthenticated`.

**Other changes to the account**

33. A forgotten-password reset leaves MFA on. The next login asks for a code.
34. A student email or password change returns a new token without asking for a code, as today, because the student is already logged in.
35. An admin who changes another staff user's password does not change that user's MFA.

**When something is down**

36. If Redis is down, accounts with MFA on cannot log in, and the response is `internal_error`. Accounts without MFA log in as today, and existing sessions keep working.
37. If a challenge is evicted from Redis, the person starts the login again (rule 14).
38. If the stored secret cannot be decrypted, the login fails with `internal_error`.

**Overlapping requests**

39. A password, Google or GitHub login that overlaps the confirmation of MFA never leaves an active session that was opened without a code. Such a login fails with `auth_error`, or its session is ended by the confirmation.
40. Two requests with the same code at once: at most one succeeds. The other gets `invalid_code`, or `mfa_challenge_expired` if both used the same challenge.
41. A profile update, password change or email change that overlaps turning MFA on or off never undoes it.

**Email and admin lists**

42. When MFA is confirmed, an email is sent to the account's address. It says that MFA was turned on and that the person should contact an admin if it was not them. It contains no secret, code or link.
43. The email is sent after MFA is saved. If sending fails, MFA stays on and the response is still a success.
44. Each entry of the staff list and the student list has `mfa_enabled`, true or false. Other responses with account data do not get this field.

Confirming, turning off and removing by an admin return `status` `"204"` without data.

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`. New codes, all with status `"400"`: `mfa_challenge_expired`, `mfa_already_enabled` and `mfa_not_enabled`.

## Data

**PostgreSQL**, the same four new columns on `student` and `user`, all nullable:

| Column | Content |
|---|---|
| `totp_secret_encrypted` | The encrypted secret. Set when the setup starts. |
| `totp_setup_started_at` | When the latest setup started. It can be confirmed for 15 minutes (rule 5). |
| `totp_confirmed_at` | When MFA was turned on. Null means MFA is off. |
| `totp_last_used_step` | The last accepted time step (rule 21) |

**Redis**, one key per challenge:

```text
Key:   elearning:mfa-challenge:{challenge_id}
Value: the account type and id, how step 1 was done, and what rule 17 needs
TTL:   5 minutes
```

**Configuration:** a new environment variable `MFA_ENCRYPTION_KEY`, 32 random bytes in Base64. The application does not start if it is missing, empty, not valid Base64 or not exactly 32 bytes long. Add it to `.env.example` without a value.

## Examples

Login with MFA on, `POST /api/v1/auth/login`, content of `data`:

```json
{
  "token": null,
  "user": null,
  "mfa_required": true,
  "challenge_id": "q3Jx...random...Zk8"
}
```

`POST /api/v1/auth/mfa/verify`:

```json
{
  "challenge_id": "q3Jx...random...Zk8",
  "code": "492039"
}
```

`POST /api/v1/mfa/totp/setup`, content of `data`:

```json
{
  "secret": "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
  "otpauth_uri": "otpauth://totp/Elearning:an%40example.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=Elearning"
}
```

## Notes for the plan

- `/api/v1/auth/**` is open to callers who are not logged in and already has the `auth-ip` limit, so the verify endpoint belongs there. The `/api/v1/mfa/**` endpoints must not be there. They are covered by `anyRequest().authenticated()`, and the two admin endpoints by the `/api/v1/admin/**` rule.
- `PasswordResetTokenStore` is the pattern for the challenge store: 32 bytes from `SecureRandom`, Base64 URL, and a TTL.
- **`RateLimiter` allows every request when Redis is unavailable.** Verify stays safe only because it must also read and delete the challenge in Redis. An error from the challenge store must therefore never be caught and treated as success.
- Rules 23 and 24 need two new `RateLimitRule` values. Each also needs an entry under `rate-limit.rules` in `application.yml`, because `RateLimiter` has no default.
- `RateLimiter` subjects must contain the account type, such as `student:5`. Otherwise student 5 and user 5 share a count.
- For rule 16, delete the challenge after the code is accepted and before the session is saved. Continue only if the delete reports that the key existed. Otherwise roll back, so that the code is not used up. If saving fails after the delete, the person logs in again.
- For rule 17, `openWithPassword` compares the password hash with the one that was checked. Two requests now lie between the two, so the challenge needs something to compare. Store a SHA-256 of the password hash in it, not the hash itself. As in spec 005, do not compare the password for Google and GitHub logins.
- For rule 39, check again whether MFA is on after the account row is locked in `LoginSessionService`. Checking only before the lock is not enough. If it is on, a login without a code fails with `auth_error`. This also protects any login added later. `replaceAll` must not have this check (rule 34).
- For rules 21 and 40, compare and save `totp_last_used_step` while the account row is locked.
- A locking query returns the account as the request loaded it before. `LoginSessionService` reads the credentials with a second query for this reason. The TOTP columns need the same.
- Changes that save the whole `student` or `user` row already lock it. The MFA changes must take the same lock (rule 41).
- Encrypt with AES-256-GCM from the JDK, with a new random nonce each time. Bind the account type and id as additional authenticated data, so that a secret copied to another row does not work.
- TOTP is RFC 6238 and needs only `javax.crypto.Mac`. The secret has 20 random bytes. The JDK has no Base32, so a small encoder is needed. Test the codes with the RFC's test vectors.
- The website draws the QR code from `otpauth_uri`. A QR image from the server would need a new dependency.
- For rules 7 and 28, check whether MFA is on before counting the attempt, and again after the account row is locked, because it may have changed in between.
- For rule 42, follow `EmailChangeRequestedEvent`: an event in `identity/api` with only the account type and id, and a listener in `notification`. Published events are stored in the database, so the event must not contain the secret.
- For rule 44, `StudentListGetVM` is used only by the student list. The staff list returns `UserVm`, which is also the `user` of a login response, so it needs its own record.
- A placeholder such as `${MFA_ENCRYPTION_KEY}` fails only when the variable is missing. An empty value, as copied from `.env.example`, has to be checked separately.
- `ddl-auto: update` adds the nullable columns. No SQL script is needed.

## Done when

**Turning on**

- [ ] A student, an instructor and an admin can each turn MFA on with Google Authenticator.
- [ ] After setup without confirmation, a login still returns a token without asking for a code.
- [ ] A wrong current password returns `current_password_incorrect`, and no secret is saved.
- [ ] A second setup makes codes of the first secret fail.
- [ ] After confirmation, the current token works and the account's other tokens fail.
- [ ] Setup and confirm with MFA on return `mfa_already_enabled`, and the old codes still work.
- [ ] Confirming without a setup returns `mfa_not_enabled`.
- [ ] Confirming more than 15 minutes after the setup returns `mfa_not_enabled`, and MFA stays off. A new setup then works.
- [ ] A missing or blank current password returns `bad_request` for setup and for turning off, and uses up no attempt.
- [ ] After confirmation, the owner gets one email without a secret or a code. If sending fails, MFA is still on.
- [ ] The seven new endpoints, except verify, return `unauthenticated` without a token.

**Logging in**

- [ ] With MFA on, password, Google and GitHub logins each return a challenge, `token` null and `user` null, and create no session. This includes `/api/v1/auth/outbound/authentication`.
- [ ] A correct code returns a working token and creates one session.
- [ ] With MFA off, all logins work as before, with `mfa_required` false and `challenge_id` null. The registration and the student email and password changes return the same two values.
- [ ] A challenge id used as a token returns `invalid_token`.
- [ ] An unknown, expired and used challenge each return `mfa_challenge_expired`.
- [ ] After a wrong code, the same challenge works with a correct one.
- [ ] A challenge from before a password change, email change or deactivation creates no session.
- [ ] A challenge from a Google or GitHub login still works after a password change.
- [ ] A challenge of a staff user who was then deleted returns `auth_error`.
- [ ] A missing or blank challenge id returns `bad_request`.
- [ ] A challenge from before MFA was turned off creates no session.

**Codes and limits**

- [ ] The codes match the test vectors of RFC 6238.
- [ ] Codes one step early or late work. Codes two steps away fail.
- [ ] A code that was used to confirm or log in returns `invalid_code` the second time, also with a new challenge.
- [ ] A code that is missing, has 5 or 7 digits or contains letters returns `bad_request`, and uses up no attempt.
- [ ] The 6th of 6 wrong codes sent right after each other returns `too_many_requests`, also when each uses a new challenge. The correct code is then refused too.
- [ ] A successful login resets the login limit.
- [ ] Student 5 reaching the limit does not affect user 5.
- [ ] Reaching the limit for setup, confirm and turn-off does not block a login.

**Turning off and removal**

- [ ] Turning off needs both the password and a code. After it, a login needs no code, all four columns are null and the account's sessions still work.
- [ ] Turning off with a wrong password returns `current_password_incorrect`, and with a wrong code `invalid_code`. MFA stays on.
- [ ] Turning off MFA that is not on returns `mfa_not_enabled`.
- [ ] After a forgotten-password reset, a login with the new password still asks for a code.
- [ ] After an admin removes the MFA of a student or staff user, their tokens fail and they can log in without a code.
- [ ] Removing the MFA of an unknown id returns `user_not_found` or `student_not_found`. For an account without MFA it returns `mfa_not_enabled`, and its tokens still work.
- [ ] An admin gets `bad_request` for their own account, and MFA stays on.
- [ ] Both admin lists show `mfa_enabled` correctly, also for an account with a setup that is not confirmed.
- [ ] A student and an instructor get `unauthorized` from both admin endpoints.

**Failures**

- [ ] With Redis stopped, an account with MFA gets `internal_error` and no session, and an account without MFA can log in.
- [ ] A secret that cannot be decrypted returns `internal_error` and creates no session.
- [ ] The application does not start when `MFA_ENCRYPTION_KEY` is missing, empty, not valid Base64 or has the wrong length.

**Concurrency** (tested on PostgreSQL and Redis)

- [ ] Two verify requests at once with the same challenge and code create one session.
- [ ] Two verify requests at once with the same challenge and different valid codes create one session, also when the older code is accepted first. The other request then gets `mfa_challenge_expired`.
- [ ] Two verify requests at once with the same code and different challenges create one session.
- [ ] A login without a code that overlaps the confirmation leaves no active session.
- [ ] A profile update, password change or email change that overlaps the confirmation does not turn MFA off. One that overlaps turning MFA off does not turn it on again.

**Finish**

- [ ] The database contains no readable secret, and no secret, code or challenge id appears in the logs.
- [ ] No response except the setup contains a secret.
- [ ] `docs/main-flows.md` describes MFA.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **Website (`elearning_ui`):**
  - All login pages, including Google and GitHub, must handle `mfa_required` and ask for the code. Release this before anyone turns MFA on, because those people cannot log in on the old website.
  - Its request to the verify endpoint must forward the browser's user agent and IP address, as spec 005 requires for the login. Otherwise the session shows the website's own server.
  - After an `invalid_code`, it should tell the person to wait for the next code, because a used code does not work again.
  - It needs a settings page that shows the status, draws the QR code and turns MFA on and off. It should say that the setup expires after 15 minutes.
  - The admin pages need a button to remove MFA, shown when `mfa_enabled` is true.
- **Students who joined with Google or GitHub** need their password to turn MFA on. It was sent in the welcome email. If they lost it, they can reset it.
- **Deployment:** `MFA_ENCRYPTION_KEY` must be set before the release, and backed up apart from the database. If it is lost, nobody with MFA can log in until their MFA is removed.
- **Lost phone:** the person contacts an admin, who must check who is asking before removing MFA.
- **A single admin who loses their phone** cannot be helped in the application. Someone with database access must set the four `totp_` columns of that row to null and end its sessions.
- **Server clock:** codes fail if it is wrong by more than about 30 seconds, so it must be synchronized.
- **Documentation:** `erd.md`, `api-reference.md` and `frontend-integration.md` in `docs/system-design` will not describe MFA until a later change.

## Open questions

None. The paths are proposals.

## Known risks, not covered

- **Someone who knows the password can take over an account without MFA.** They log in, turn MFA on with their own phone, and the owner's sessions end. A password reset, Google and GitHub do not help the owner, because all of them then need the code. The email of rule 42 warns the owner, and an admin can remove the MFA. Staff may not get the warning, because someone with their password can change their email first.
- **A stolen admin token can remove the MFA of other accounts.** Together with the password change that admins can already make for staff, this allows a takeover of any other staff account. Spec 006 accepted the same kind of risk.
- **Someone who knows the password can block the owner's login** by using up the attempts. They can also keep guessing at the limited speed: about 480 codes a day, which is a chance of roughly 0.15% per day.
- **Limits are weaker when Redis has problems.** While it is down, the limit for turning MFA off does not apply, but the password and a code are still needed. When it is full, it can evict a count, which then starts again.
- **Phishing:** a fake website can ask for the code and use it at once. Only passkeys prevent this.
- **MFA protects the login only.** A stolen token works without a code until its session is ended.
- **Changing the encryption key** is not supported. All secrets would have to be encrypted again.
- **No email is sent** when MFA is turned off or removed.
