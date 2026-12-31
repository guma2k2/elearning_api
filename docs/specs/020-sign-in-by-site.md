# 020: Each website only signs in its own kind of account

**Status:** Approved on 2026-12-31 and coded the same day. One [open question](#open-questions) is left, for the release.
**Module:** `identity`

| Site | Address on a developer machine | Who can sign in | Sign-up |
|---|---|---|---|
| Student | `http://localhost:3000` | Students | Yes |
| Instructor | `http://instructor.localhost:3000` | Users with `ROLE_INSTRUCTOR` | No, an admin creates the account |
| Admin | `http://admin.localhost:3000` | Users with `ROLE_ADMIN` | No, an admin creates the account |

| API | Endpoint | Change |
|---|---|---|
| Log in | `POST /api/v1/auth/login` | Needs the site. Only finds accounts of that site |
| Register | `POST /api/v1/auth/register` | Needs the site. Only works on the student site |
| Start social login | `GET /api/v1/auth/social-login/{registrationId}` | Needs the site. Only works on the student site |
| Finish social login | `POST /api/v1/auth/outbound` | Same |
| Finish social login, old version | `POST /api/v1/auth/outbound/authentication` | Same |

## Context

- **One login serves everyone.** It looks for the email in the staff table, then in the student table, and accepts whatever it finds. The API does not know which website the person is on.
- **The browser does not call the API.** The Next.js server of `elearning_ui` does, and sends neither the browser's `Origin` nor its host. The API therefore cannot see the site today, and the website has to send it.
- **Registering always creates a student,** and a social login with an unknown email does too. Without a change, both would also create students from the instructor and admin sites.
- **Instructors and admins are created by an admin** with `POST /api/v1/admin/users`. Their role never changes afterwards (spec 018).

## Decided

- The website forwards the address of the site in a header. The API maps it to a role.
- Only students can sign up.
- An account on the wrong site gets the same answer as a wrong password.
- A sign-in without a site, or with an unknown one, is rejected.
- Registering on a staff site returns the existing `unauthorized`.
- Only the website signs in. There is no mobile app.
- Social login on a staff site is refused for everyone with the existing `staff_password_login_required`.

## Do

- Check the site before the account in the endpoints above.
- Set the three addresses per environment.
- Answer on the wrong site as if the account did not exist.

## Don't

- Don't add sign-up for instructors or admins.
- Don't guess the site from `Host`, `Referer` or the email, and don't fall back to a default site.
- Don't check the site on other endpoints. What a logged-in account may do still depends on its role.
- Don't change who can create staff, or how emails are compared.
- Don't change the CORS settings.
- Don't include the website changes. They are listed under [Impact](#impact-on-existing-work).
- Don't add dependencies to `pom.xml`.

## Rules

**The site**

1. The website sends the address of the site in the header `X-Site-Origin`: scheme, host and, if it is not the default one, port. For example `http://instructor.localhost:3000`.
2. The address must equal one of the three configured addresses. Upper and lower case do not matter. Everything else does: another port, `https` instead of `http`, or another subdomain is an unknown site.
3. A missing, empty or unknown address returns `invalid_site`. This is checked before the account, so it uses up no login attempt and no code request, and no email is sent. Only a request that is not valid in itself, such as broken JSON or a missing field, gets `bad_request` before that.
4. The addresses are settings. The student site uses the existing `UI_URL`. The instructor and admin sites get `UI_INSTRUCTOR_URL` and `UI_ADMIN_URL`. With `dev` they default to the addresses in the first table. With `prod` they are required, and the app does not start without them.
5. The app does not start when two sites have the same address, or when an address has a path or a slash at the end.

**Log in with a password**

6. The account is found by email as today. If its role does not belong to the site, the answer is `auth_error`, whether the password is right or wrong.
7. Each role belongs to exactly one site. An admin cannot sign in on the instructor site, and nobody from staff can sign in on the student site.
8. On the wrong site, the state of the account is not revealed either: a deactivated, unverified or MFA account also gets `auth_error`, and no MFA challenge is created.
9. A login on the wrong site counts as a failed login, like a wrong password. The count and the lock belong to the email, so they are shared by all sites: a locked email gets `account_locked` everywhere.
10. On the right site nothing changes, including MFA, `account_disabled` and `account_not_verified`.
11. `POST /api/v1/auth/mfa/verify` does not need the site. Its challenge only exists after a first step on the right site.

**Sign up**

12. Registering on the student site works as today.
13. Registering on the instructor or admin site returns `unauthorized`. No account is created, no code is sent, and no code request is used up. The answer is the same whether or not the email exists.

**Social login**

14. On the student site, Google and GitHub work as today. Staff still get `staff_password_login_required` there.
15. On the instructor and admin sites, starting or finishing a social login returns `staff_password_login_required`. The provider is not called, and no student is created.

**Not affected**

16. Existing sessions stay valid. The site is only checked when signing in.
17. Verifying, resending a code and resetting a password stay as they are: without a site, and for students only.

## Errors

| Code | `status` | When |
|---|---|---|
| `invalid_site` (new) | `"400"` | The site is missing or unknown |
| `auth_error` | `"400"` | Wrong email or password, or the account belongs to another site |
| `unauthorized` | `"403"` | Registering on a staff site |
| `staff_password_login_required` | `"400"` | Social login on a staff site, or by staff on the student site |

The new code needs a Vietnamese text in `messages_vi.properties` (spec 017).

## Examples

A student with the correct password on the instructor site:

```http
POST /api/v1/auth/login
X-Site-Origin: http://instructor.localhost:3000

{ "email": "student@example.com", "password": "secret123" }
```

```json
{
  "status": "400",
  "message": "Email or password is incorrect",
  "data": "auth_error"
}
```

The same request without the header:

```json
{
  "status": "400",
  "message": "This website is not known",
  "data": "invalid_site"
}
```

## Data

There are no new tables, columns or scripts.

## Notes for planning

- **Rules 6 and 8:** `AuthenticationService.checkPasswordAndLogIn` already returns `auth_error` for an unknown email before it checks the password. The role check belongs at the same place. After the password check, `account_disabled` and `account_not_verified` would already have been thrown.
- **Rule 6, same email in both tables:** the checks prevent this, but two requests at the same moment can still cause it. Staff wins today, and `TokenAuthenticator` depends on that because it loads the account by email. Keep that order, and don't choose the table by site: the student would get a token that never works.
- **Rule 9:** `LoginLockService.attempt` counts every `ApplicationException` from the login. The role check must run inside it, and the check of rule 3 before it.
- **Rule 13:** `register` checks the password requirements and the code limit first. The site check must come before both.
- **Rule 15:** `/auth/outbound` clears the state cookie before it signs in. That stays.
- **Tests:** about 20 test classes call these endpoints without the header and will get `invalid_site`. They need the header, best added in one shared place.

## Done when

**The site**

- [x] Without the header, with an empty one and with an unknown address, all five endpoints return `invalid_site`.
- [x] The right host with another port or scheme returns `invalid_site`. The right address in capital letters works.
- [x] More `invalid_site` requests than the login and code limits allow do not lock the email or use up a code request.
- [x] With `prod`, the app does not start without `UI_INSTRUCTOR_URL` or `UI_ADMIN_URL`. It does not start when two addresses are equal.

**Log in**

- [x] With the correct password, all 9 combinations of student, instructor and admin with the three sites are tested: 3 return a token, 6 return `auth_error`.
- [x] On the wrong site, the response body is identical for a correct password, a wrong password and an unknown email.
- [x] On the wrong site, a deactivated account, an unverified student and an account with MFA get `auth_error`. No session and no MFA challenge is created.
- [x] On the right site, those three get `account_disabled`, `account_not_verified` and a challenge, as today.
- [x] A challenge from the right site can be finished without the header.
- [x] Failed logins on two sites add up to one count. Once the email is locked, the right site returns `account_locked` too.

**Sign up and social login**

- [x] Registering on the student site works as today.
- [x] Registering on the instructor and admin sites returns `unauthorized`, for a new and for an existing email. No student is created and no email is sent.
- [x] Social login on the instructor and admin sites returns `staff_password_login_required` at the start and at the end, with both finishing endpoints. The provider is not called and no student is created.
- [x] Social login on the student site works as today.

**Concurrency**

- [x] Many logins for one email at the same time, spread over the three sites, check no more passwords than the lockout allows.
- [x] The same correct login sent to the right and the wrong site at the same time creates exactly one session.

**Finally**

- [x] A token from before the change still works.
- [x] `invalid_site` is in Vietnamese with `Accept-Language: vi`.
- [x] The header, the new error and the new variables are in `frontend-integration.md` and `README.md`.
- [x] The test classes created or updated for this spec pass.

## Impact on existing work

- **Release together.** Until the website sends the header, nobody can log in or register. The website can be released first, because the API ignores the header today.
- **Website (`elearning_ui`):**
  - Its login route, both social login routes and the proxy route used for registering must send `X-Site-Origin`. It must come from the address the browser opened, not from a value in the request body.
  - The instructor and admin sites should hide sign-up and social login.
  - The site needs to answer on the three addresses. Today everything is on one address, with staff pages under `/admin`.
- **Server:** the two new subdomains need DNS, certificates and the two new variables.
- **Swagger, Postman and scripts** must send the header to log in.

## Open questions

1. **What are the real addresses in production?** They are needed for the release, not for the code.

## Known risks, not covered

- **The header is not a security barrier.** Anyone who calls the API directly can send any site. They still need the right password, and the account keeps only its own role. The rule separates the websites, it does not protect a stolen password.
- **Someone who only mixes up the sites gets no hint,** and can lock their own email by trying again. This follows from the decision to answer like a wrong password.
- **Staff who forget their password** still need an admin, also on their own site.
