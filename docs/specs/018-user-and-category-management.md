# 018: User and category management

**Status:** Approved by thuan on 2026-12-28, including the 9 answers under "Settled questions". Coded on the branch `features/user-and-category-management`. Checked against the code later that day, which changed rules 7, 11, 14, 23, 33 and 34, the plan notes and the known risks.
**Modules:** `identity`, `course`
**Related:** "Rule 015-3" means rule 3 of `docs/specs/015-notifications.md`. This spec removes the part of that rule about ending the login sessions when an admin changes a role, because no API changes roles any more. Spec 017 is already coded and merged into `dev`, so start from `dev`.

"Users" in this spec are staff: admins and instructors. Students are in their own table.

The spec has 2 parts that can be released separately:

- **A. Users:** no more role changes, protection of the own admin account, deleting users, validation.
- **B. Categories:** hiding unpublished categories, at most 2 levels, validation.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Update a user | `PUT /api/v1/admin/users/{id}` | Admins, instructors (themselves) | No longer changes `role`. Admins cannot deactivate themselves. Validation |
| Create a user | `POST /api/v1/admin/users` | Admins | Validation, `ROLE_STUDENT` is refused |
| Change the own email | `PUT /api/v1/admin/users/email` | Admins, instructors | The duplicate check ignores case |
| Get a user | `GET /api/v1/admin/users/{id}` | Admins | Returns the right error, `user_not_found` |
| Activate or deactivate a user | `PUT /api/v1/admin/users/{id}/status/{status}` | Admins | Not for the own account. An unknown id is an error |
| Delete a user | `DELETE /api/v1/admin/users/{id}` | Admins | Not for the own account. A clear error when the user has data |
| Activate or deactivate a student | `PUT /api/v1/admin/students/{id}/status/{status}` | Admins | An unknown id is an error |
| User list, student list | `GET /api/v1/admin/users/paging`, `/admin/students/paging` | Admins | Newest first, limited `pageSize` |
| Create or update a category | `POST /api/v1/admin/category`, `PUT /api/v1/admin/category/{id}` | Admins | Validation, at most 2 levels |
| Get one category (new) | `GET /api/v1/admin/category/{id}` | Admins | Also returns hidden categories |
| Category list for admins | `GET /api/v1/admin/category/paging` | Admins | Newest first, limited `pageSize` |
| Public categories | `GET /api/v1/category/{id}`, `/category/name/{name}`, `/category/parents` | Everyone | Only visible categories |
| Create or update a course | `POST /api/v1/admin/courses`, `PUT /api/v1/admin/courses/{id}` | Admins, instructors | A hidden category cannot be chosen |

## Context

The problems below were tried on the code of `dev` with PostgreSQL, except where it says "from the code".

### A. Users

- **Admins can change the role of other users and their own** when they update a user.
- **Admins can deactivate and delete themselves,** so the system can end up without an admin.
- **Deleting an instructor who has courses returns `internal_error`.** From the code, the same happens to users with Q&A answers, earnings or payouts.
- **A user can be created without an email,** or with `ROLE_STUDENT`.
- **Emails can be duplicated:** two users can have emails that differ only in case, and a user can be created with the email of a student.
- **Invalid data returns `internal_error`:** a missing gender or role, February 30, a name over 20 characters, an email over 50, a photo address over 255.
- **Any real date is accepted as a birth date** (from the code), also one in the future. A year such as 999999999 is too large for PostgreSQL and returns `internal_error`.
- **Getting an unknown user says "Email 999999 already exists".**
- **Activating or deactivating an unknown id reports success,** for users and students.
- **The user list shows the oldest first.** The student list has no fixed order (from the code).

### B. Categories

- **Hidden categories (`is_publish = false`) are still public,** by id, by name, and as children in `/category/parents`.
- **A course can be put into a hidden category** (from the code), although instructors cannot see that category.
- **A category can be created with an empty or missing name,** and two names can differ only in case.
- **Categories can have more than 2 levels,** but courses on level 3 are not found when filtering by the level 1 category. The public APIs also return only one level of children.
- **A name over 40 or a description over 255 characters returns `internal_error`.**
- **The admin list shows the oldest first.**

**Both parts:** `pageSize=0` returns `internal_error`. The user list even accepts `pageSize=100000`.

## Decided

- Updating a user no longer changes the role.
- Admins cannot deactivate or delete themselves.
- Users with data can only be deactivated, not deleted.
- Categories have at most 2 levels.
- Hiding a category does not hide its courses, but no other course can be put into it.
- The birth date of staff is from 1900 until today.
- Admins who handled payouts, payments or certificates can be deleted.
- The student flows do not change, also when a student uses the email of a staff user in another case.
- The three admin lists have at most 50 entries per page.

## Terms

- **Deactivate a user:** set `active = false`. The user cannot log in, and the data stays.
- **Visible category:** a category with `is_publish = true` whose parent, if any, also has `is_publish = true`.
- **Hidden category:** every other category.
- **Level 1, level 2:** a category without a parent, and a category whose parent is on level 1.

## Do

- Remove `role` from the request that updates a user.
- Stop admins from deactivating or deleting themselves.
- Return clear errors instead of `internal_error` for invalid data and for deletions that are not possible.
- Keep unpublished categories out of the public category APIs.
- Stop new courses from being put into hidden categories.
- Limit categories to 2 levels.
- Fix the order and paging of the admin lists.

## Don't

- Don't add an API that changes roles.
- Don't move the courses of a deleted user to someone else.
- Don't add soft deletion for users. Deactivating is enough.
- Don't change the login: the email is still case-sensitive there, as today.
- Don't change how students register, log in with Google or GitHub, or change their email.
- Don't fix old data, because there is only dev test data.
- Don't hide courses when their category is hidden.
- Don't add validation to the API where students update their own profile (`PUT /api/v1/students/profile`).
- Don't include website changes, and don't update the documents in `docs/`.
- Don't add dependencies to `pom.xml`.

## Rules

### A. Users

**Role**

1. The role is only chosen when a user is created. `PUT /api/v1/admin/users/{id}` has no `role` field. If a request still sends `role`, the server ignores it, without an error and without a change, also when the caller is an admin or the value is unknown.
2. The response of this API still has `role`, which is the saved one. Because the role cannot change, it is no longer a reason for an update to end login sessions. Changing the email, setting a new password and deactivating still end them, as today.
3. When a user is created, `role` is required and must be `ROLE_ADMIN` or `ROLE_INSTRUCTOR`.

**Protecting the own account**

4. Admins cannot deactivate themselves, neither with the status API nor by updating themselves with `active: false`. Both return `own_account_not_allowed`, and no other field of the request is saved.
5. Admins cannot delete themselves. The API returns `own_account_not_allowed`.
6. When instructors update their own profile, `active` is still ignored without an error, as today.

**Deleting and deactivating**

7. A user who has courses, Q&A answers, earnings or payouts cannot be deleted. The API returns `user_in_use` and deletes nothing. The admin deactivates the user instead. Payouts that an admin marked as paid, payments that an admin reviewed and certificates that an admin revoked do not count: that admin can be deleted, and those records keep the id.
8. A user without such data is really deleted, as today. Their login sessions, notifications and payout bank account are deleted too.
9. Activating or deactivating an unknown user returns `user_not_found`, and an unknown student `student_not_found`. Deactivating an inactive account still succeeds.
10. `GET /api/v1/admin/users/{id}` with an unknown id returns `user_not_found`.

**Email**

11. The email of a staff user must not be used by another user or by a student, ignoring case. A duplicate returns `user_email_duplicated`. This applies when a user is created, when an admin updates a user, and when staff change their own email. The email is saved exactly as sent. The checks for students stay as they are.
12. An update without `email`, or with null, keeps the saved email, whoever the caller is.
13. An update that keeps the same email skips the duplicate check, so an old account with a duplicate can still change its other fields.

**Validation**

14. Invalid data returns `bad_request`, and nothing is saved:

| Field | Condition | API |
|---|---|---|
| `email` | Required, valid format, at most 50 characters | Create |
| `email` | If sent: not empty, valid format, at most 50 characters | Update, own email change |
| `first_name`, `last_name` | Not blank, at most 20 characters | Create, update |
| `gender` | Required | Create, update |
| `role` | Required, see rule 3 | Create |
| `day`, `month`, `year` | Form a real date, from 1900-01-01 until today (UTC) | Create, update |
| `photo` | At most 255 characters | Create, update |

15. A value outside the enum, such as `"gender": "abc"`, still returns `invalid_enum_value`, as today. `ROLE_STUDENT` is in the enum but not allowed, so it returns `bad_request`.
16. Passwords still follow the password policy of spec 008. Nothing changes there.

**Lists**

17. The user list is sorted by `updated_at`, latest first. For equal times, the higher `id` comes first. Activating or deactivating a user does not change `updated_at`, as today.
18. The student list is sorted by `id`, highest first, so the newest students are on top, with and without `keyword`.
19. `pageNum` is at least 0 and `pageSize` is from 1 to 50. Anything else returns `bad_request`. This applies to the user list, the student list and the admin category list. The defaults stay the same.

### B. Categories

**Hidden and visible**

20. The three public APIs return only visible categories. Getting a hidden category by id or name returns `category_not_found`, as for one that does not exist. `childrens` also has only visible categories.
21. Hiding a level 1 category also hides its children in the public APIs, although their own `is_publish` does not change. When the parent is visible again, the children with `is_publish = true` are too.
22. Admins see every category in their list and in `GET /api/v1/admin/category/{id}`. This new API returns the same data as `GET /api/v1/category/{id}`, and `category_not_found` for an unknown id.
23. Courses in a hidden category do not change: they can still be found, bought and learned, and `breadcrumb` still has the category name. Filtering courses by the name of that category also works as today. A course cannot be created in a hidden category or moved into one, whoever the caller is: the API returns `category_not_found` and saves nothing. A course that is already in it can still be edited while `category_id` stays the same.

**Two levels**

24. The parent must be on level 1. A parent on level 2 returns `category_too_deep`.
25. A category with children cannot become a child. The API returns `category_too_deep`.
26. Choosing the category itself or one of its descendants as the parent still returns `parent_category_cannot_be_itself`. This is checked before rules 24 and 25.
27. Rules 24 and 25 are only checked when `parent_id` changes. An existing level 3 category can therefore still be renamed or hidden.

**Name and description**

28. `name` is required, not blank and at most 40 characters. `description` has at most 255 characters. Anything else returns `bad_request`.
29. Spaces at the start and end of `name` are removed before it is checked and saved.
30. Names must be unique, ignoring case. A duplicate returns `category_name_duplicated`. "Phát triển" and "phat trien" are different names, because accents count. An update that keeps the same name skips the duplicate check.

**List and deletion**

31. The admin list is sorted by `updated_at`, latest first. For equal times, the higher `id` comes first.
32. The conditions for deleting stay the same: a category with children returns `category_has_children`, and one with courses returns `category_has_courses`. Deleting a category never deletes courses or child categories with it.

### Concurrent requests

33. Two requests save the same email for two users, or the same name for two categories, at the same time, by creating or by updating: one succeeds, the other gets `user_email_duplicated` or `category_name_duplicated`.
34. A course is created while its user or category is being deleted: either the deletion gets `user_in_use` or `category_has_courses`, or creating the course returns `user_not_found` or `category_not_found`. Moving a course into a category that is being deleted works the same way. No course is lost, and no request gets `internal_error`.

## Error codes

Errors keep the format of the project: HTTP 200, the status code in `status` and the error code in `data`. There are 3 new codes, all with `status` `"400"`:

| Code | `message` |
|---|---|
| `own_account_not_allowed` | `You cannot deactivate or delete your own account` |
| `user_in_use` | `User 5 has courses or other records and cannot be deleted. Deactivate the account instead` |
| `category_too_deep` | `Categories can have at most 2 levels` |

`user_in_use` replaces `user_has_courses`. The old code is in `ErrorCode` but was never returned, so remove it and its text in `messages_vi.properties`. The 3 new codes also need Vietnamese texts there, and new validation errors need texts in `messages.properties` and `messages_vi.properties` (spec 017).

## Data

There are no new tables, columns or scripts. The length limits above are the lengths of the existing columns. In `elearning_data.sql`, categories have at most 2 levels.

## Examples

`PUT /api/v1/admin/users/2`, called by an admin. There is no `role`:

```json
{
  "email": "instructor@example.com",
  "first_name": "In",
  "last_name": "Structor",
  "gender": "FEMALE",
  "active": true,
  "day": 2,
  "month": 3,
  "year": 1991
}
```

`PUT /api/v1/admin/users/1/status/false`, when the logged-in admin has id 1:

```json
{
  "status": "400",
  "message": "You cannot deactivate or delete your own account",
  "data": "own_account_not_allowed"
}
```

`POST /api/v1/admin/category` with a level 2 category as `parent_id`:

```json
{
  "status": "400",
  "message": "Categories can have at most 2 levels",
  "data": "category_too_deep"
}
```

## Notes for planning

- **Rules 1 and 2:** remove `role` from `UserPutVm`, and `setRole` and `roleChanged` from `UserServiceImpl.update`. The tests `aRoleChangeEndsEverySessionOfThatUserOnly` in `LoginSessionTest` and `aRoleChangeClosesTheConnection` in `WebSocketSecurityTest` check role changes, so they have to be changed or removed. `UserServiceTest` and `UserControllerTest` also create a `UserPutVm` with a role.
- **Rules 4 and 5:** compare with `CurrentStaff.id()`, not with the email, as `UserServiceImpl.update` already does. A student and a staff user can have the same id, so these rules don't apply to the student API.
- **Rule 7:** `identity` must not import `course`, `order` or `discussion`. The simplest way is to delete, `flush` at once, and turn the foreign key error of the database into `user_in_use`. This also covers the deletion of a user in rule 34. The ids in `Payout.paidBy`, `Payment.reviewedBy`, `PaymentTransaction.handledBy` and `Certificate.revokedBy` have no foreign key, so they do not block the deletion, as rule 7 wants.
- **Rule 9:** the queries `updateStatusUser` and `updateStatusStudent` should return the number of updated rows. 0 means not found.
- **Rule 11:** `StaffCredentialService.changeEmail` already checks the student table, but `UserServiceImpl.create` and `update` don't. The two `countByExistedEmail` queries are case-sensitive, and the student flows (`AuthenticationService`, `EmailChangeService`) use them too. Don't change them, but add separate queries for staff. `AuthenticationService.register` calls `findByEmail(...).orElseThrow()` after the count, so a count that ignores case would make it return `internal_error`.
- **Rule 14:** `LocalDate.of` throws `DateTimeException` for an invalid date, so check it first or turn it into `bad_request`. `EnumPattern` accepts null, so `@NotNull` is needed as well.
- **Rule 14, birth date:** check the range before saving, because `LocalDate` accepts years that PostgreSQL cannot store.
- **Rules 17 and 31:** the code calls `sort.descending()` but ignores the result, and `Sort` does not change itself.
- **Rule 19:** use `MAX_PAGE_SIZE`, `INVALID_PAGE_NUMBER` and `INVALID_PAGE_SIZE`, which are already in `Constants`.
- **Rule 20:** the results of `/category/parents` and `/category/name/{name}` are cached in Redis for 1 hour. Creating, updating and deleting categories already clears the cache. After the deployment, old data can still show for up to 1 hour, unless those keys are deleted.
- **Rule 23:** `CourseServiceImpl.create` and `update` load the category with `findById`. `update` only does so when `category_id` changes, so the check belongs there.
- **Rule 28:** `CategoryPostVM` already has `@NotEmpty`, but it has no effect because `CategoryController` lacks `@Valid`.
- **Rules 32 and 34:** `Category` declares `cascade = ALL` and `orphanRemoval` for `courses` and `childrenList`. A course that is created between the check and the deletion could be deleted with the category. Remove both declarations. A foreign key error does not directly show whether courses or children caused it, so lock the row of the category before checking for both and deleting it, in one transaction. A course or child that is being saved at the same time then either is found by the check or fails itself.
- **Rule 33:** `StaffCredentialService.changeEmail` already turns the error of the unique constraint into `user_email_duplicated`. `UserServiceImpl.create` and `update` and `CategoryServiceImpl.create` and `update` don't. `UserServiceImpl.update` also has to flush, because the error otherwise comes only at the commit.
- **Rule 34:** creating or moving a course can fail on the foreign key of the user or of the category. Lock both rows for reading when they are loaded, so that neither can fail. Title and slug are unique too, but creating and moving a course already lock those.
- **Spec 017** has added `timezone` and `language` to `UserPutVm` and `UserServiceImpl.update`. They stay as they are.

## Done when

### A. Users

- [x] An admin updates a user and sends another `role`, or an unknown one: the other fields are saved, `role` does not change in the response or the database, and that user stays logged in. The result is the same when admins update themselves.
- [x] Changing the email, setting a new password and deactivating a user still end that user's sessions.
- [x] Admins who deactivate themselves with either API, or delete themselves, get `own_account_not_allowed`. The database does not change, and they stay logged in.
- [x] Admins can still activate, deactivate and delete other admins.
- [x] An instructor who updates the own profile with `active: false` stays active.
- [x] Deleting a user with courses, Q&A answers, earnings or payouts, with one test for each, returns `user_in_use` and changes nothing in the database.
- [x] Deleting a user who only has login sessions, notifications and a payout bank account succeeds.
- [x] An unknown id returns `user_not_found` in the APIs that get, update, delete, activate and deactivate users, and `student_not_found` in the student status API.
- [x] An email that another user or a student already has, in the same or another case, returns `user_email_duplicated` on create, update and own email change.
- [x] An update without `email` does not change the email.
- [x] Every condition of rule 14 has a test with an invalid value. A value of exactly the maximum length is saved. No request gets `internal_error`.
- [x] The birth dates 1900-01-01 and today are saved. 1899-12-31, tomorrow, February 30 and the year 999999999 return `bad_request`.
- [x] An admin who marked a payout as paid can be deleted, and the payout keeps `paid_by`.
- [x] A student can still register with an email that differs only in case from the one of a staff user or another student, as today.
- [x] The user updated last is on top of the user list. The newest student is on top of the student list, with and without `keyword`.

### B. Categories

- [x] A category with `is_publish = false` and its children are in none of the three public APIs. When the parent is published again, its published children show again at once.
- [x] Admins see hidden categories in their list and in `GET /api/v1/admin/category/{id}`. Instructors and students get `unauthorized` there, and callers who are not logged in get `unauthenticated`.
- [x] Courses in a hidden category are still in the search and in the course details.
- [x] Creating a course in a hidden category, or moving one into it, returns `category_not_found` for admins and instructors. This also applies to a published category with a hidden parent.
- [x] A course that is already in a hidden category can be edited when `category_id` stays the same.
- [x] Creating a level 3 category, moving a category below level 2, and moving a category with children below another one all return `category_too_deep`.
- [x] Choosing the category itself or its child as the parent returns `parent_category_cannot_be_itself`.
- [x] A level 3 category that is already in the database can be renamed when `parent_id` stays the same.
- [x] A missing, empty or blank name, a name of 41 characters, and a description of 256 characters return `bad_request`, on create and update.
- [x] "Marketing", "marketing" and " Marketing " count as duplicates.
- [x] The category updated last is on top of the admin list.
- [x] Deleting a category with children or courses returns the same errors as before, and the database does not change.

### Both

- [x] In all three lists, a `pageSize` of 1 and 50 works. 0, 51 and `pageNum=-1` return `bad_request`.
- [x] Rules 33 and 34 hold for two requests at the same time on PostgreSQL. Rule 33 is tested for creating and for updating.
- [x] The 3 new error codes and the new validation errors are in Vietnamese with `Accept-Language: vi`.
- [x] The test classes created or updated for this spec, and `ModulithStructureTest`, pass.

## Impact on existing work

- **A user form that still offers the role** will show the old role after saving, without an error. Remove the role field in the next website update.
- **A wrong role chosen on create** means deleting that user and creating it again. If it cannot be deleted, the role has to be fixed in the database.
- **Admin screens that use `GET /api/v1/category/{id}`** get `category_not_found` for hidden categories. They have to use `GET /api/v1/admin/category/{id}`.
- **Course forms that offer hidden categories,** for example from the admin category list, get `category_not_found` when one is chosen.
- **Clients that send a `pageSize` over 50** to the three admin lists get `bad_request`.
- **Clients that leave out `gender`, or create a user with `ROLE_STUDENT`,** get `bad_request`.

## Settled questions

thuan agreed to proposals 1 to 5, and answered questions 6 to 9 after the check against the code.

1. **Stop admins from deactivating and deleting themselves?** Yes. If it is needed, another admin does it.
2. **Can users with data only be deactivated, not deleted?** Yes. This covers Q&A answers, earnings and payouts, not only courses. Deleting them would lose the payout history.
3. **At most 2 levels of categories?** Yes. The search and the public APIs only support 2 levels today.
4. **Does hiding a category hide its courses?** No. To stop selling a course, use the status of that course.
5. **At most 50 entries per page in the three admin lists?** Yes, like the course lists in spec 010.
6. **Can a course be put into a hidden category?** No, for admins and instructors alike (rule 23).
7. **Do the student flows also ignore case when they compare with staff emails?** No. They stay as they are (rule 11).
8. **Can an admin who handled payouts, payments or certificates be deleted?** Yes (rule 7).
9. **Which birth dates are allowed for staff?** From 1900 until today (rule 14).

## Known risks, not covered

- **The last two admins deactivate or delete each other at the same moment:** the system can end up without an admin. This is very unlikely and can be fixed in the database.
- **Two requests at the same time with emails or names that differ only in case** can both succeed, because the database constraints are case-sensitive.
- **A student uses the email of a staff user in another case,** by registering, with a social login or by changing the email. Both accounts then exist.
- **A deleted admin is still named in old records,** as an id in payouts, payments and revoked certificates that belongs to nobody any more.
- **Two admins change the parents of two related categories at the same time:** this can create a level 3. No data is lost, and the API can fix it.
