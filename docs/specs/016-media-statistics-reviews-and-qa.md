# 016: Videos, statistics, reviews and Q&A

**Status:** Approved on 2026-12-27. The choices are listed under "Settled questions".
**Related:** "Rule 010-37" means rule 37 of `docs/specs/010-course-search-and-content.md`. "Rule 37" means rule 37 of this file.

This spec has 4 parts that can be coded and deployed separately. The chosen order is B, C, D, then A:

| Part | Content | Rules | Modules | Script |
|---|---|---|---|---|
| **A. Uploads and videos** | Only people with access can watch a video | 1 to 26 | `media`, `course`, `common`, `infra/aws` | `add_videos.sql`: stop the app and run it before the deployment |
| **B. Statistics and dashboard** | The numbers are correct and match each other | 27 to 51 | `analytics`, `order`, `payment`, `learning`, `identity`, `review` | `add_revenue_statistics.sql`: run it before the deployment, and again right after it |
| **C. Course reviews** | One review per student for each course | 52 to 61 | `review`, `common` | `limit_reviews_and_widen_discussions.sql`: run it before the deployment |
| **D. Lecture Q&A** | No emails, pages, limits on new posts | 62 to 76 | `discussion`, `common` | Same script as part C |

**For all 4 parts**

- Don't include website changes. They come later.
- Each part updates the sections of `docs/main-flows.md` and `docs/system-design` that it changes, because they would otherwise describe the old behaviour.
- Don't change the dependencies in `pom.xml`, except for the two changes in part A: add `software.amazon.awssdk:cloudfront` and remove `cloudinary-http44`.
- Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.
- While coding, run only the tests of the feature. A part is done only after one full run of `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Part A. Uploads and videos

This part has 3 smaller parts. A1 and A2 must be deployed together. A3 can come later.

- **A1. Uploads:** a video goes straight from the browser to S3, and only staff can upload one.
- **A2. Watching:** the server checks access and returns a link that expires after 4 hours.
- **A3. Removing unused videos:** keeps the storage within the free plan.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Get a video upload link | `POST /api/v1/admin/videos` | Instructors, admins | **New** |
| Report a finished upload | `POST /api/v1/admin/videos/{id}/complete` | The uploader, admins | **New** |
| Get a watch link | `GET /api/v1/lectures/{id}/video` | Enrolled students, course owner, admins | **New** |
| Create, update a lecture | `POST /api/v1/admin/lectures`, `PUT /api/v1/admin/lectures/{id}` | As today | `video` is the id of a video, not a link |
| Learning screen, course and section details for staff | `GET /api/v1/courses/{slug}/learn`, `/api/v1/admin/courses/{id}`, `/api/v1/admin/sections/{id}` | As today | `video_id` is an id and cannot open the video |
| Upload images and files | `POST /api/v1/medias`, `POST /api/v1/medias/presigned-upload` | Logged-in accounts | Refuse videos, see rules 9 to 12 |
| Download a file | `GET /api/v1/medias/download` | Logged-in accounts | Refuses video links |

### Context

The points below come from reading the code on `dev`. They were not tried out.

- **Video links are public and never expire.** The API returns them only to people with access (spec 002), but anyone who has a link can watch the video forever. Spec 002 lists this risk and leaves it open.
- **Any account can upload videos,** students included. A file can have up to 100 MB.
- **The `video` of a lecture accepts any text.** The server does not check that it is an uploaded video.
- **The delete API may not delete videos on Cloudinary.** It does not send the kind of file, so [Cloudinary assumes an image](https://cloudinary.com/documentation/deleting_assets_tutorial.md).
- **The code already has** S3 storage, direct upload links, and CloudFront reading a private bucket (`infra/aws/media-storage.yml`). Cloudinary is still the default.

### Already decided

- Videos are stored on S3 and played through CloudFront, with watch links that expire after 4 hours.
- Cloudinary is removed. S3 is the only storage.
- The system is used for development, tests and demos, so it must stay within the free plans.
- The videos on Cloudinary today are only test data, so they are not moved. Instructors upload the videos they need again.

### Terms

- **Staff:** an instructor or an admin.
- **Ready video:** a video that was uploaded and then confirmed with the `complete` API.
- **Watch link:** a CloudFront link with a signature and an expiry time.
- **Unused video:** a video that is in no visible lecture. Deleted (hidden) lectures don't count.

### Do

- Keep videos from being opened without a valid watch link.
- Check access every time a watch link is requested.
- Let staff upload large videos without going through the server.
- Let people put only videos they uploaded themselves into a lecture.
- Delete unused videos automatically.

### Don't

- Don't add DRM or watermarks, and don't try to stop downloads or screen recording.
- Don't convert or compress videos, and don't create several quality levels.
- Don't resume interrupted uploads. They start again from the beginning.
- Don't read the length of a video. Instructors still enter `duration`, as today.
- Don't add free preview lectures.
- Don't tie links to an IP address, and don't limit the number of devices.
- Don't move old videos from Cloudinary, and don't delete them automatically.
- Don't protect images and files. Their links stay public.

### Rules

#### A1. Uploads

**Videos**

1. Only staff can get an upload link. Students get `unauthorized`.
2. Only `video/mp4` and `video/webm` are accepted. Other types return `media_type_not_allowed`.
3. A video can have up to 2 GB. Larger videos return `max_upload_size_exceeded`. An environment variable can change this limit.
4. An upload link works for 10 minutes. An upload that started before then may finish. The link accepts only the declared type and number of bytes, and cannot overwrite an existing file.
5. After the upload, the client calls `complete`. The server checks that the file is on S3 before it marks the video as ready. Without the file it returns `video_not_uploaded`, and the client can call it again later. Calling it several times succeeds.
6. Someone else's video, or one that does not exist, returns `video_not_found`. Admins can use everyone's videos.

**Putting a video into a lecture**

7. When `video` differs from the stored value, the video must be ready and uploaded by the caller. Otherwise the response is `video_not_found` or `video_not_uploaded`, and nothing is saved. Admins can use everyone's videos.
8. When `video` is unchanged, it is not checked again, so an instructor can still edit a lecture whose video an admin added. Sending null removes the video, as today. Several lectures can use the same video.

**Images and files**

9. Students can upload only images. Staff can upload images and files.
10. An image can have up to 5 MB. A file can have up to 100 MB, as today.
11. The `type` `VIDEO`, and the `type` `FILE` with a declared content type of `video/*`, return `media_type_not_allowed`. Otherwise a video could end up in the public area.
12. Rules 9 to 11 apply to both upload APIs for images and files. The limit of 60 uploads per user per hour covers images, files and videos together.

**Storage**

13. Cloudinary is removed. All new files are stored on S3. Old images with a Cloudinary link still show.
14. `GET /medias/download` only downloads files in the public area of S3 and old Cloudinary links. A video link returns `media_url_not_allowed`, even with a valid signature.

#### A2. Watching

15. Nobody can open a video on CloudFront or S3 without a watch link that is still valid. Images and files can be opened.
16. Enrolled students, the course owner and admins can get a watch link. Other students get `course_not_enrolled`, other instructors get `unauthorized`, and anonymous callers get `unauthenticated`.
17. Access does not depend on the status of the course. An enrolled student can still watch when the course is no longer sold, and an admin can watch a course under review.
18. A lecture that does not exist or was deleted returns `lecture_not_found`. A lecture without a video returns `lecture_has_no_video`.
19. A watch link expires 4 hours after the request, and every call returns a new link. An environment variable can change this time.
20. After a link expires, the player cannot load more of the video. The client calls the API again and continues from the same position.
21. No other API returns a watch link. The `video_id` in other APIs is only an id.
22. The public course page still has no `video_id`, as in spec 002.

#### A3. Removing unused videos

23. Every hour, the system checks for videos that have been unused for 1 day without a break, and deletes them. This includes unfinished uploads, replaced videos and the videos of deleted lectures.
24. A video that is used again within that day is not deleted, and the next count starts from zero.
25. A video that is being deleted cannot be put into a lecture. It returns `video_not_found`.
26. When S3 fails to delete a file, the error is logged and the next run tries again. A failure with one video does not stop the others.

### Error codes

There are 3 new codes, and `presigned_upload_not_supported` is removed, because S3 always supports direct uploads:

| Code | `status` | `message` |
|---|---|---|
| `video_not_found` | `"400"` | `Video 0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11 not found` |
| `video_not_uploaded` | `"400"` | `Video 0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11 is not uploaded yet` |
| `lecture_has_no_video` | `"400"` | `Lecture 40 has no video` |

### Data

New table `video`:

| Column | Content |
|---|---|
| `id` | UUID, also the file name on S3 |
| `uploaded_by` | The staff account that uploaded it. Null after that account is deleted |
| `file_name`, `content_type`, `size_bytes` | As declared for the upload |
| `uploaded_at` | Null means not ready |
| `unused_since` | When the system first saw the video unused. Null means in use |
| `deleted_at` | The video is being deleted |

`lecture.video_id` becomes a UUID. The old links move to the column `old_video_url` for reference. The app does not read it.

**`docs/sql/add_videos.sql`**, stop the app and run it before the deployment:

```sql
BEGIN;

CREATE TABLE IF NOT EXISTS public.video (
    id uuid PRIMARY KEY,
    uploaded_by bigint REFERENCES public."user" (id) ON DELETE SET NULL,
    file_name varchar(255) NOT NULL,
    content_type varchar(50) NOT NULL,
    size_bytes bigint NOT NULL,
    uploaded_at timestamp(6),
    unused_since timestamp(6),
    deleted_at timestamp(6),
    created_at timestamp(6),
    updated_at timestamp(6)
);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = 'public' AND table_name = 'lecture'
                 AND column_name = 'video_id' AND data_type <> 'uuid') THEN
        ALTER TABLE public.lecture RENAME COLUMN video_id TO old_video_url;
    END IF;
END $$;

ALTER TABLE public.lecture ADD COLUMN IF NOT EXISTS video_id uuid
    CONSTRAINT fk_lecture_video REFERENCES public.video (id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_lecture_video_id ON public.lecture (video_id);

COMMIT;
```

The script was run twice on PostgreSQL 16 with `elearning_data.sql`: all 14 lectures kept their old link, and the second run changed nothing.

Once everything works, drop the column `old_video_url` and delete the old videos by hand in the Cloudinary console. Until then the old links can still be watched.

### Examples

**Get an upload link**, `POST /api/v1/admin/videos`:

```json
{ "file_name": "intro.mp4", "content_type": "video/mp4", "content_length": 104857600 }
```

`data` of the response:

```json
{
  "id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
  "upload_url": "https://bucket.s3.ap-southeast-1.amazonaws.com/videos/0b0c1c5e-...?X-Amz-Signature=...",
  "headers": { "content-type": "video/mp4", "content-length": "104857600", "if-none-match": "*" },
  "expires_at": "2027-01-15T03:40:00Z"
}
```

The client sends the file to `upload_url` with `PUT` and these headers (browsers send `content-length` themselves), calls `complete`, and then saves the lecture with `"video": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11"`. `complete` returns `id`, `file_name` and `size_bytes`.

**Get a watch link**, `GET /api/v1/lectures/40/video`:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "url": "https://d111111abcdef8.cloudfront.net/videos/0b0c1c5e-...?Expires=1800000000&Signature=...&Key-Pair-Id=K2JCJMDEHXQW5F",
    "expires_at": "2027-01-15T07:30:00Z"
  }
}
```

### Notes for planning

**AWS**

- **Separate folders:** images and files in `media/`, videos in `videos/`. In CloudFront, require a signature by default and open only `media/*` to the public. A new folder that nobody configured is then blocked, not exposed.
- **Signatures:** add a `PublicKey` and a `KeyGroup` to `media-storage.yml`, with the public key as a parameter. The bucket policy must also let CloudFront read `videos/*`.
- **Permissions of the API:** add `s3:PutObject`, `s3:DeleteObject` and `s3:GetObject` for `videos/*`, and `s3:ListBucket` for the bucket. Without `ListBucket`, S3 answers 403 instead of 404 for a missing file, and rule 5 would report the wrong error.
- **Free plan:** [CloudFront's Free plan](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.md) includes 100 GB of delivery and 5 GB of S3 storage a month and supports signed links. The current template does not subscribe to it, so it is billed by usage. The plan needs an AWS WAF web ACL. AWS says that [CloudFormation can subscribe to the plan](https://aws.amazon.com/about-aws/whats-new/2026/09/cloudfront-flat-rate-pricing-plans-api/). This was not tried on a real AWS account.

**Backend**

- **Dependency:** add `software.amazon.awssdk:cloudfront` for [`CloudFrontUtilities`](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/CFPrivateDistJavaDevelopment.html). Its version is already in the AWS BOM. Remove `cloudinary-http44`. thuan approved both changes.
- **The private key** is only in an environment variable and never committed, because the repository is public. New variables: `MEDIA_CLOUDFRONT_KEY_PAIR_ID`, `MEDIA_CLOUDFRONT_PRIVATE_KEY`, `MEDIA_VIDEO_MAX_SIZE` (default 2GB), `MEDIA_VIDEO_LINK_TTL` (default 4h). Remove `SPRING_CLOUDINARY_*` and `MEDIA_STORAGE`. Don't log watch links or upload links.
- **Modules:** the `video` table belongs to `media`. `course` may already use `media`. `media` needs the id of the staff account, so it must be allowed to use `identity`. `identity` depends only on `common`, so there is no cycle.
- **Rule 1:** `/api/v1/admin/**` is for admins only today. Add `/api/v1/admin/videos/**` to the instructors' group, before that line.
- **Rule 5:** call S3 outside the transaction. Rule 7 only reads `uploaded_at`, so it does not call S3.
- **Rule 7:** compare the uploader by the id of the staff account, not by email. A student and a staff account can share an email.
- **Rule 8:** the current client may send `""` to remove a video. Check that Jackson reads `""` as null for a UUID.
- **Rule 10:** Spring's `max-file-size` applies to every file, so check the 5 MB limit separately in `MediaServiceImpl`.
- **Rule 14:** `downloadFile` reads the whole file into memory, so a link to a 2 GB video could exhaust the server's memory. For S3, accept only paths of the exact form `/media/{uuid}`. Checking the host name is not enough.
- **Rule 16:** reuse `EnrollmentLookup.requireCourseAccess`, which is already in `course`.
- **Rules 23 to 26:** lock the `video` row with `select ... for update`, then check in a separate statement whether a lecture uses it, and then set `deleted_at`. Saving a lecture must also lock the `video` row before its checks. With the check and the deletion in one statement, a video that was just added to a lecture could be deleted. Delete the stored file after the transaction ends, and the row after that. `media` must not call `course`, so the job belongs in `course` or uses an interface that `course` implements.
- **Code that reads `video_id` as text:** `Lecture.hasTimedVideo`, `LectureServiceImpl.requireOtherVideo`, `LectureRepository.findVideoIdsByCourseId` and `requireReady` in `CourseServiceImpl`.
- **Tests:** two tests run with `media.storage=cloudinary` and need new settings. Mock S3, and create a key pair in the test to verify signatures.

### Done when

#### A1. Uploads

- [x] An instructor and an admin get an upload link. A student gets `unauthorized`, and an anonymous caller gets `unauthenticated`.
- [x] `video/quicktime`, `image/png` and an empty type are refused. Exactly 2 GB is accepted, and one more byte is refused.
- [x] `complete` before the upload returns `video_not_uploaded`, and succeeds after it. Calling it twice, also at the same time, succeeds.
- [x] When S3 fails, `complete` returns `media_upload_failed`, and the video is still not ready.
- [x] Another instructor who calls `complete` or puts the video into their own lecture gets `video_not_found`. An admin can do both.
- [x] A video that is not ready, an unknown id and a link are all refused in a lecture, and nothing is saved. A link returns `bad_request`.
- [x] An instructor can change the title of a lecture whose video an admin added.
- [x] A course on sale still needs at least one lecture with a video, as in spec 010.
- [x] A student can upload a 5 MB image, but not a larger one and not a `FILE`. Both upload APIs give the same result.
- [x] `VIDEO`, and `FILE` with the type `video/mp4`, are refused by both APIs.
- [x] `download` refuses a validly signed video link and paths like `/media/../videos/{id}`. An old image on Cloudinary can still be downloaded.

#### A2. Watching

- [x] An enrolled student, the course owner and an admin get a link. A student who is not enrolled, another instructor, an anonymous caller, and a student with the same email as the course owner do not.
- [x] An enrolled student still gets a link when the course is `UNPUBLISHED`. An admin gets one when it is `UNDER_REVIEW`.
- [x] A deleted lecture returns `lecture_not_found`. A lecture without a video returns `lecture_has_no_video`.
- [x] The signature can be verified with the public key, and `expires_at` is 4 hours after the call.
- [x] The responses of the learning screen and for staff contain no video link.
- [ ] On real AWS: a valid link plays and can be skipped through. An expired link, a changed link, a link without a signature and a direct S3 link are refused. Images still open without a signature.

#### A3. Removing videos

- [x] A video unused for less than 1 day is kept. From 1 day on, its file and its row are deleted.
- [x] Unfinished uploads, replaced videos and the videos of deleted lectures are removed. A video still used by another lecture is kept.
- [x] A video is put into a lecture while the job is deleting it: either the lecture is saved and the video stays, or the response is `video_not_found` and the video is deleted (tested on PostgreSQL).
- [x] When S3 fails for one video, the others are still deleted, and that one is deleted by a later run.

#### General

- [x] The script runs twice without errors on an old database.
- [x] A staff account that uploaded videos can be deleted, and students can still watch those videos.
- [ ] No Cloudinary code, settings or dependency is left, except for allowing downloads of old files.
- [x] The app starts with placeholder AWS settings.

### Impact on existing work

- **The current website cannot play videos after the deployment,** because `video_id` is no longer a link. The instructor's screen for adding videos stops working too. Deploy the website and the API together.
- **No lecture has a video at first,** until instructors upload them again. Courses on sale can still be bought during that time, so upload the videos before a demo.
- **During that time, students can finish lectures without a video themselves,** as spec 014 allows, so they could get a certificate without watching.
- **Running the app locally needs S3 settings.** Without an AWS account the app starts with placeholder values, but uploading and watching do not work. This also applies to images.
- **Instructors should put a video into a lecture within 1 day of uploading it.** After that they have to upload it again.

### Known risks, not covered

- **A deleted video cannot be restored,** even when an instructor deleted the lecture by mistake and wants to use the video again.
- **A watch link can still be shared for 4 hours.** Buyers can also download a video or record their screen. Stopping that needs DRM.
- **Some browsers may not play a video.** The server checks only the declared type, not the content or the codec. MP4 with H.264 and AAC works best.
- **Videos stutter on slow connections,** because there is only one quality level. Compress videos before uploading them.
- **The total storage is not limited.** Three 2 GB videos already exceed the free 5 GB, and S3 bills the rest.
- **Instructors still enter `duration`,** so it can differ from the real video.

## Part B. Statistics and dashboard

Make every statistic use the right unit, count only successful orders, leave out money that has to be refunded, and match the others. Based on specs 011, 012 and 013, which are on `dev`.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Dashboard | `GET /api/v1/statistic/dashboard` | Admins, instructors | Counts orders and students correctly |
| Revenue over time | `GET /api/v1/statistic/time` | As above | `total` is in đồng, not divided by 100. Leaves out refunds |
| Revenue by course | `GET /api/v1/statistic/course` | As above | Has `course_id` and an order. Leaves out refunds |
| Excel over time | `GET /api/v1/statistic/time/export` | As above | **New**, replaces the `POST` |
| Excel by course | `GET /api/v1/statistic/course/export` | As above | **New**, replaces the `POST` |
| Best sellers | `GET /api/v1/orders/beseller-courses` | Everyone | Counts only successful orders |

### Context

The bugs below were found by reading the code on `dev`. They were not tried out.

**Revenue**

- **It is divided by 100.** `GET /statistic/time` divides the total by 100, and the Excel file divides it again. A revenue of 1,000,000đ shows as 10,000 in the API and 100 in Excel. Since part G of spec 012, the data is stored only in đồng, so nothing needs to be divided.
- **Refunds are not left out.** A student who paid for a course they already had gets the money back, but it still counts as revenue of the admin and the instructor.
- **Each place uses a different date.** The admin's revenue over time uses the payment date. The instructor's revenue, and the revenue by course, use the order date. Around the end of a month the two pages therefore don't match.
- **It is off by 7 hours.** The order date is stored in the server's time zone. The Docker image sets none, so an order at 06:00 on the 1st in Vietnam counts for the month before.
- **The statistics by course are grouped by title.** The database allows each title only once, so no courses are merged today, but the id is the safer key.

**Dashboard**

- **The number of orders includes unpaid and failed ones,** for both admins and instructors.
- **An instructor's number of orders is really the number of courses in orders.** An order with 2 of their courses counts as 2.
- **An instructor's number of students is really the number of enrollments.** Someone who takes 3 courses counts as 3.

**Other bugs**

- **The Excel file contains whatever the client sends,** because the server does not calculate it. A missing number in the Excel file by course returns `internal_error`.
- **A badly formatted date, or a missing parameter, returns `internal_error`** instead of `bad_request`.
- **Best sellers count failed orders too.** Spec 012 lists this bug and leaves it open.

### Decided in earlier specs

- Revenue is what students actually paid, after promotions and coupons (rule 011-10).
- Instructors see the revenue **before it is shared** (spec 013). Their own part is in `/api/v1/payouts`.
- Payments under review and unmatched transactions are not revenue (rules 012-4 and 012-73).

### Terms

- **Successful order:** an order with the status `SUCCESS`.
- **Doubly paid course:** a course that the student already had before the order succeeded, so its money has to be refunded.
- **Sale:** one course in a successful order that is not a doubly paid course.
- **Revenue:** the sum of `final_price` over sales, in đồng.

### Do

- Use one definition of revenue and one point in time on every page.
- Store when an order succeeded, and which courses were doubly paid.
- Let the server calculate the numbers in the Excel files.

### Don't

- Don't add new figures or charts, not even a total revenue on the dashboard.
- Don't show the system's profit after paying instructors.
- Don't change how spec 013 calculates what instructors are paid.
- Don't rename the labels `Th 1` and `Day 1`.
- Don't add summary tables or a cache for statistics.

### Rules

#### B1. Revenue

27. Revenue over time, by course and in Excel is always the sum of `final_price` over sales. The unit is đồng, and nothing is divided by 100 anywhere.
28. `PENDING` and `FAILURE` orders and doubly paid courses don't count. Money to be refunded is left out as soon as the order succeeds, without waiting for an admin to mark the refund as done.
29. Revenue belongs to the moment the order became `SUCCESS`, in Vietnam time. The earnings of spec 013 use the same moment, so the statistics and the payout page agree on the month.
30. The revenue of a past month no longer changes. Money that arrives late, or that an admin accepts later, counts for the month in which it is recorded.
31. Admins see every course, including those of admins. Instructors see only their own.
32. For the same period, the total over time always equals the total by course.

#### B2. Revenue over time

33. `year` is required, from 1 to 9999. `month` is optional. A month outside 1 to 12 still returns `invalid_month`.
34. Without `month`, the response has all 12 months. With `month`, it has every day of that month. Periods without revenue are 0. The order and the labels stay as today.

#### B3. Revenue by course

35. `from` and `to` are required, in the form `yyyy-MM-dd HH:mm:ss`, in Vietnam time. Both are included, and `to` includes that whole second.
36. Each course is one row, grouped by id: `course_id`, `course`, `quantity` with the number of sales, and `price` with the revenue.
37. Rows are sorted by `price` from high to low, then by `course_id` from low to high. A course without sales is not shown. A course sold for 0đ is shown with a `price` of 0.

#### B4. Dashboard

38. `total_orders`: the number of successful orders with at least one sale. For an instructor, only sales of their own courses count. Each order counts once. Orders of 0đ count too.
39. `total_students`: for an admin, the number of student accounts with a verified email. For an instructor, the number of different students enrolled in their courses.
40. `total_reviews`: only `PUBLISHED` reviews.
41. `total_courses`: all courses with any status, as today.

#### B5. Excel export

42. The two `GET .../export` APIs take the same parameters as the matching view APIs, and the server calculates the numbers for what the caller may see.
43. The numbers in the file equal those of the view API. The columns, headings and file names stay as today.
44. The two `POST .../export` APIs are removed.

#### B6. Best sellers

45. Courses are sorted by the number of sales. A course without sales is not shown. The `PUBLISHED` condition, the maximum number and the 5-minute cache stay the same.

#### Errors and access

46. A missing or badly formatted parameter, a date that does not exist such as 31/02, or a `from` after `to` returns `bad_request`. A month out of range follows rule 33.
47. Students get `unauthorized`. Anonymous callers get `unauthenticated`.
48. There are no new error codes.

#### Concurrent requests

49. The status, the time of success, the mark for doubly paid courses and the earnings of spec 013 are saved in one transaction. A reader sees all of them or none.
50. A payment event that is delivered again changes neither the time of success nor the marks.
51. When two orders for the same course are paid at the same time, only one creates a sale. The other is doubly paid.

### Data

| Table | New column | Content |
|---|---|---|
| `orders` | `completed_at` | When the order became `SUCCESS`, in Vietnam time. Null until then |
| `order_detail` | `already_owned` | `true` for a doubly paid course. Default `false` |

**`docs/sql/add_revenue_statistics.sql`** adds the columns and fills them for old orders. Run it **before** the deployment, and again **right after** it for orders that succeeded in between.

```sql
BEGIN;

ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS completed_at timestamp(6);
ALTER TABLE public.order_detail ADD COLUMN IF NOT EXISTS already_owned boolean NOT NULL DEFAULT false;

-- The time of the earnings comes first, so revenue and payouts are in the same month.
UPDATE public.orders o
SET completed_at = coalesce(
    (SELECT min(e.earned_at) FROM public.instructor_earning e
     JOIN public.order_detail od ON od.id = e.order_detail_id WHERE od.order_id = o.id),
    (SELECT max(p.pay_date) FROM public.payment p WHERE p.order_id = o.id AND p.status = 'COMPLETED'))
WHERE o.status = 'SUCCESS' AND o.completed_at IS NULL;

-- A refunded course never has an earning. Orders where that alone does not explain the refund are left to an admin.
WITH unearned AS (
    SELECT od.id, sum(od.final_price) OVER (PARTITION BY od.order_id) AS total, p.refund_amount
    FROM public.order_detail od
    JOIN public.orders o ON o.id = od.order_id AND o.status = 'SUCCESS'
    JOIN public.payment p ON p.order_id = o.id AND p.status = 'COMPLETED' AND p.refund_amount > 0
    WHERE od.final_price > 0
      AND NOT EXISTS (SELECT 1 FROM public.instructor_earning e WHERE e.order_detail_id = od.id)
)
UPDATE public.order_detail od
SET already_owned = true
FROM unearned
WHERE od.id = unearned.id AND unearned.total = unearned.refund_amount AND NOT od.already_owned;

COMMIT;
```

Then run this check. It must return 0 rows. It also finds successful orders without a completed payment, which would otherwise be missing from the revenue. If it returns rows, an admin corrects `already_owned` or `completed_at` of those orders by hand:

```sql
SELECT o.id, o.completed_at, p.amount, p.refund_amount,
       coalesce(sum(od.final_price) FILTER (WHERE od.already_owned), 0) AS marked
FROM public.orders o
LEFT JOIN public.payment p ON p.order_id = o.id AND p.status = 'COMPLETED'
JOIN public.order_detail od ON od.order_id = o.id
WHERE o.status = 'SUCCESS'
GROUP BY o.id, p.id
HAVING o.completed_at IS NULL
    OR coalesce(sum(od.final_price) FILTER (WHERE od.already_owned), 0) <> coalesce(p.refund_amount, 0);
```

The script was run twice on PostgreSQL 16 with reduced tables. Normal orders, partly and fully refunded orders and orders of 0đ were all filled in correctly. The second run changed no rows. For a partly refunded order that also has a course of an admin, the script cannot tell which course it was, and the check lists it as intended.

### Examples

An instructor has course 1 for 126,000đ and course 2 for 270,000đ:

- **Order A** succeeded on 10/01/2027: both courses, 396,000đ paid.
- **Order B,** by someone else, succeeded on 03/02/2027: both courses, 396,000đ paid, but the student already had course 1. 126,000đ has to be refunded.

`GET /api/v1/statistic/time?year=2027`, the first two rows:

```json
[{ "name": "Th 1", "total": 396000 }, { "name": "Th 2", "total": 270000 }]
```

`GET /api/v1/statistic/course?from=2027-01-01 00:00:00&to=2027-02-28 23:59:59`:

```json
[
  { "course_id": 2, "course": "Spring Boot", "quantity": 2, "price": 540000 },
  { "course_id": 1, "course": "Java Core", "quantity": 1, "price": 126000 }
]
```

The total of both APIs is 666,000đ. `total_orders` is 2.

### Notes for planning

- **Rules 27 and 32:** admins and instructors both read from `order_detail`, in the `order` module. Remove `PaymentRepository.findByYear` and `findByMonthAndYear`, the two matching methods in `PaymentService`, and `PaymentStatisticDto`. `SePayApiTest` uses them to calculate revenue, so change it too.
- **Rules 28, 49 and 50:** `PaymentCompletedEventListener.complete` already knows the `newDetails`. Mark the other courses as `already_owned` there.
- **Rule 29:** read the time from `VietnamClock` once and use it for both `completed_at` and the `earned_at` of `EarningRecorder`. If it is read twice, an order at the end of a month could fall into two different months.
- **Rules 33 to 35:** filter by a range, `completed_at >= start` and `< end`, and don't filter with `EXTRACT`. Add one second to `to` and compare with less than, because the column stores microseconds.
- **Rule 46:** declare required parameters with `required = false` and `@NotNull`, like `AdminPayoutController.getDue`. Use `DateTimeUtils.PATTERN_REQUEST` to refuse dates that don't exist.
- **`already_owned`** needs `@ColumnDefault("false")`, because `ddl-auto` is `update` and the table already has data.
- **Existing test:** `OrderPriceTest.revenueIsWhatStudentsPaidForSuccessfulOrders` changes `created_at` and expects a result divided by 100, so update it to the new rules.
- **Part C** does not change the statuses of reviews, so rule 40 stays valid whichever part comes first.

### Done when

#### B1 to B3. Revenue

- [x] The example above gives exactly those numbers, for both an admin and the instructor.
- [x] `PENDING` and `FAILURE` orders and orders under review are not in the revenue. An order that an admin accepted with `ACCEPT` is.
- [x] Orders paid through VNPay and SePay and orders of 0đ follow the same rules.
- [x] Full refund: the revenue, the number of sales and the number of orders don't go up. Marking the refund as done changes nothing more.
- [x] An order placed at 23:58 on 31/01 that succeeded at 00:01 on 01/02 belongs to February, even when the JVM runs in UTC. The instructor's earning belongs to February too.
- [x] An order that succeeded at 23:59:59.5 counts when `to` is 23:59:59.
- [x] The total of the 12 months, the total of all days of those months, and the total by course for the whole year are equal.
- [x] February of a leap year has 29 days. A year without orders returns 12 zeros.
- [x] Each course is one row, and the order follows rule 37, also for courses with the same revenue.
- [x] An instructor does not see the revenue of someone else's course, even when both courses are in the same order.

#### B4. Dashboard

- [x] An order with 2 courses of one instructor counts as 1. A failed order does not count.
- [x] A student who takes 3 courses of one instructor counts as 1.
- [x] Unverified accounts and reviews that are not approved don't count.
- [x] A system without data returns four zeros.

#### B5 and B6. Excel, best sellers

- [x] Open the file and read it back: every cell equals the view API, for both an admin and an instructor.
- [x] The two `POST .../export` APIs are gone.
- [x] A course with many failed orders does not rank above a course with more real sales.

#### Errors, access and concurrency

- [x] Each missing parameter, a bad format, 31/02, a `year` of 0 and of 10000, and a `from` after `to` return `bad_request` in both the view and the export APIs.
- [x] A `month` of 0 and of 13 returns `invalid_month`.
- [x] Access follows rule 47.
- [x] Rules 49 to 51 hold for concurrent requests on PostgreSQL.

#### General

- [x] Running the script twice does not change the result. Orders it cannot decide show up in the check.

### Impact on existing work

- **`total` in `/statistic/time` is 100 times larger than before.** A client that multiplies by 100, as the old documentation says, must stop doing so at the same time as the deployment, or it shows wrong numbers.
- **Clients must use `GET` for the Excel export,** and send parameters instead of a list.
- **Some numbers go down:** the numbers of orders, students and reviews, because nothing is counted too often any more.

### Known risks, not covered

- **Refunds outside the system,** for example after a complaint, don't reduce the revenue, as in spec 013.
- **An admin who accepts a payment that is too low with `ACCEPT`** still gives the full revenue of the order's price, as in spec 012.
- **The fees of VNPay, SePay and the bank** are not deducted from the revenue.
- **A paid order that the system has not finished processing** is not in the revenue until it becomes `SUCCESS`.

## Parts C and D. Course reviews and Q&A

The two parts share a script, so they are written together, but they can be coded separately. Part C **changes a decision of spec 010**: a student can no longer review a course several times.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Write a review | `POST /api/v1/reviews` | As today | Refuses a second review. Validates the content |
| Edit a review | `PUT /api/v1/reviews/{id}` | As today | Validates the content |
| Reviews of a course | `GET /api/v1/reviews/search/{courseId}` | Everyone | Fixed order across pages |
| Review moderation list | `GET /api/v1/admin/reviews/paging` | Admins | Has an order and the refusal `reason`, `pageSize` up to 50 |
| Approve, refuse, submit again | `PUT /api/v1/admin/reviews/{id}/status` | As today | Refusing needs a reason. Approving clears the old one |
| Question lists | `GET /api/v1/question-lecture/lectures/{lectureId}`, `section/{sectionId}`, `course/{courseId}` | As today | **The response changes from an array to a page.** No emails |
| View one question | `GET /api/v1/question-lecture/{id}` | People with access to the course | **New** |
| Ask, edit a question | `POST /api/v1/question-lecture`, `PUT /api/v1/question-lecture/{id}` | As today | Validates the content, no emails. Limits new questions |
| Student answers | `POST /api/v1/student-answer`, `PUT /api/v1/student-answer/{id}` | As today | Validates the content, no emails. Limits new answers |
| Staff answers | `POST /api/v1/user-answer`, `PUT /api/v1/user-answer/{id}` | As today | Validates the content, no emails |

### Context

The points below come from reading the code on `dev`. They were not tried out.

#### C. Course reviews

- **A student can review a course several times,** and every approved review counts for the rating. One person can push a course's rating up or down.
- **Empty reviews are saved.** Content longer than 255 characters returns `internal_error`.
- **A missing `course_id` when creating, or a missing `status` when moderating, returns `internal_error`.**
- **When an admin refuses without a reason, the student still sees the reason of the previous refusal.** After an approval, "my courses" still returns the old reason.
- **The moderation list does not return the refusal reason,** so admins cannot see why a review was refused before.
- **The moderation list has no order,** so reviews can repeat or go missing between pages. `pageSize` has no limit.
- **The public list is sorted only by `created_at`.** Reviews with the same time have no fixed order. The sample data has many of them.
- **An admin who approves while the student is editing can overwrite the new content with the old,** because both save the whole row.

#### D. Q&A

- **The API returns the emails of the people who ask and answer** to everyone in the course, including the instructor's.
- **Empty questions and answers are saved.** More than 255 characters, or a missing `lecture_id` or `question_lecture_id`, returns `internal_error`. 255 characters are also too few to paste some code.
- **The three lists return every question at once,** and run at least 2 queries for each question.
- **Questions have no order.**
- **Answers are sorted wrongly across months.** The code compares dates as `dd/MM/yyyy` text, so an answer from 01/07 comes before one from 12/06.
- **The number of questions is not limited.** With spec 015, each question sends an email to the instructor. Spec 015 left the limit to this part.
- **Deleting a question while someone answers it** can return `internal_error`.

### Decided earlier and unchanged

- Only enrolled students can write and edit reviews, questions and answers (spec 003).
- An admin must approve a review. Editing an approved review needs a new approval (rule 010-35).
- `rating_star` is from 1 to 5 (rule 010-36). Only approved reviews count for the rating (rule 010-5).
- The public review API has no emails and no refusal reasons (rule 010-8). The admins' moderation list still has emails (rule 010-9).
- Questions of a hidden lecture are not in the lists, but can still be edited, deleted and answered by id (rule 010-17).
- A question with answers cannot be deleted (`question_already_answered`).

### Terms

- **Approved review:** a review with the status `PUBLISHED`.
- **Refuse:** an admin changes a review to `UNPUBLISHED`, also when taking down an approved one.
- **Staff:** an instructor or an admin.
- **People with access to the course:** enrolled students, the course owner and admins.

### Do

- Allow one review per student for each course, and enforce it with a database constraint.
- Validate the content of reviews, questions and answers, and allow longer texts.
- Remove emails from every Q&A response.
- Give the lists pages and a fixed order, with a fixed number of queries for the question lists.
- Limit how many new questions and answers each student can post.

### Don't

- Don't add an API to delete reviews.
- Don't let instructors reply to reviews.
- Don't drop the approval of reviews, and don't change how the rating is calculated.
- Don't submit a refused review again automatically when the student edits it. The student still does that with the existing API.
- Don't split the answers of a question into pages.
- Don't add search, votes, a "solved" mark or a filter for unanswered questions.
- Don't filter offensive words, and don't change or remove HTML in the content.
- Don't change the WebSocket channel and notifications. They belong to spec 015.
- Don't change the review numbers on the dashboard. They belong to part B.

### Rules

#### C. Course reviews

**One review per course**

52. A student has at most one review for each course, whether it is waiting for approval, approved or refused. Creating a second one returns `review_already_exists` and saves nothing. The student edits the existing review with `PUT /reviews/{id}`.
53. When two requests create a review for the same course at the same time, one succeeds and the other gets `review_already_exists`.
54. A course that does not exist and a student who is not enrolled are checked before rule 52, with the same error codes as today.
55. Duplicate reviews already in the database are cleaned up once by the script: it keeps the one created last, whatever its status, and deletes the others. That is also the review that students see in "my courses" (rule 010-37).

**Content**

56. Invalid data returns `bad_request` and saves nothing:

| Field | Condition |
|---|---|
| `content` | Not blank, at most 2,000 characters |
| `course_id` | Required when creating. Ignored when editing, as today |
| `status` | Required |
| `reason` | At most 255 characters. Not blank when an admin refuses |

**Moderation**

57. Refusing saves the new reason in place of the old one. Approving clears the reason. When the student edits or submits again, the old reason stays, so that both the student and the admin can still see it. Each review in the moderation list has a `reason`, which is `""` when there is none.
58. A `reason` sent with a status other than `UNPUBLISHED` is ignored.
59. When a student edits a review while an admin changes its status, both changes are saved, and the student's new content is not lost.

**Lists**

60. The moderation list is sorted by `updated_at`, newest first. For equal times, the higher `id` comes first. `pageNum` starts at 0 and `pageSize` is from 1 to 50. Other values return `bad_request`. The defaults stay the same.
61. The public list is still sorted by `created_at` with `sortDir`, as today. Equal times are sorted by `id`, in the same direction as `sortDir`.

#### D. Q&A

**Emails**

62. No Q&A response has an `email`, for any caller, admins included. This applies to `student` in questions and `user` in answers, when viewing, creating and editing. `id`, `first_name`, `last_name`, `photo` and `role` stay.
63. A student and a staff account can have the same `id`, because they are in two tables. To find out who the author is, compare both `id` and `role`.

**Content**

64. Invalid data returns `bad_request` and saves nothing:

| Field | Condition |
|---|---|
| Question: `title` | Not blank, at most 255 characters |
| Question: `description` | Optional, at most 5,000 characters |
| Answer: `content` | Not blank, at most 5,000 characters |
| `lecture_id`, `question_lecture_id` | Required when creating. Ignored when editing, as today |

65. Content is stored and returned exactly as entered, including HTML.

**Lists and pages**

66. All three lists have the parameters `pageNum` (default 0) and `pageSize` (default 20, from 1 to 50). Other values return `bad_request`. `data` is a page like in other APIs, no longer an array.
67. The newest question comes first. For equal times, the higher `id` comes first.
68. Each question has all its answers, from students and staff, oldest first by their real creation time. Answers with the same time always have the same order.
69. The number of SQL queries for a page does not grow with the number of questions or answers.
70. An unknown id still returns an empty list in the three lists, as today.

**View one question**

71. `GET /question-lecture/{id}` returns one question with its answers, like one item of the list. It is needed because the notifications of spec 015 open a question directly, and that question may not be on the first page.
72. Access is the same as for the three lists: a student who is not enrolled gets `course_not_enrolled`, and another instructor gets `unauthorized`. A question that does not exist, or that belongs to a hidden lecture, returns `question_lecture_not_found`.

**Limits on new posts**

73. Each student can create up to 10 questions and 30 answers an hour, across all courses. The two limits are counted separately. Beyond them the response is `too_many_requests` with the number of seconds to wait, and nothing is saved. The allowance refills gradually, like the existing limits.
74. Only requests with valid data and access use up the allowance. Edits, deletions and staff answers are not limited.
75. When Redis is down, requests are let through, like with the existing limits.

**Concurrent requests**

76. When a question is deleted while someone answers it, either the answer is saved and the deletion gets `question_already_answered`, or the question is deleted and the answer gets `question_lecture_not_found`. Never `internal_error`.

### Error codes

There is 1 new code:

| Code | `status` | `message` |
|---|---|---|
| `review_already_exists` | `"400"` | `You have already reviewed course 12` |

### Data

| Table | Change |
|---|---|
| `review` | The pair of `student_id` and `course_id` is unique (`uk_review_student_course`). `content` becomes `text` |
| `question_lecture` | `description` becomes `text`. Index on `lecture_id` |
| `student_answer`, `user_answer` | `content` becomes `text`. Index on `question_lecture_id` |

The script **permanently deletes duplicate reviews**. Before running it, look at the reviews it would delete:

```sql
SELECT * FROM (
    SELECT r.*, row_number() OVER (
        PARTITION BY student_id, course_id ORDER BY created_at DESC NULLS LAST, id DESC) AS position
    FROM public.review r
    WHERE student_id IS NOT NULL AND course_id IS NOT NULL
) ranked
WHERE position > 1;
```

**`docs/sql/limit_reviews_and_widen_discussions.sql`**, run it before the deployment:

```sql
BEGIN;

-- Keeps the newest review of each student for each course.
DELETE FROM public.review r
USING (
    SELECT id, row_number() OVER (
        PARTITION BY student_id, course_id ORDER BY created_at DESC NULLS LAST, id DESC) AS position
    FROM public.review
    WHERE student_id IS NOT NULL AND course_id IS NOT NULL
) ranked
WHERE ranked.id = r.id AND ranked.position > 1;

ALTER TABLE public.review DROP CONSTRAINT IF EXISTS uk_review_student_course;
ALTER TABLE public.review ADD CONSTRAINT uk_review_student_course UNIQUE (student_id, course_id);

-- Clears old refusal reasons from approved reviews.
UPDATE public.review SET reason_refused = NULL
WHERE status = 'PUBLISHED' AND reason_refused IS NOT NULL;

ALTER TABLE public.review ALTER COLUMN content TYPE text;
ALTER TABLE public.question_lecture ALTER COLUMN description TYPE text;
ALTER TABLE public.student_answer ALTER COLUMN content TYPE text;
ALTER TABLE public.user_answer ALTER COLUMN content TYPE text;

CREATE INDEX IF NOT EXISTS idx_question_lecture_lecture_id ON public.question_lecture (lecture_id);
CREATE INDEX IF NOT EXISTS idx_student_answer_question_lecture_id ON public.student_answer (question_lecture_id);
CREATE INDEX IF NOT EXISTS idx_user_answer_question_lecture_id ON public.user_answer (question_lecture_id);

COMMIT;
```

The script was run twice on PostgreSQL 16 with `elearning_data.sql`. The sample data has no duplicate reviews, so 3 were added for the test: the script kept only the newest one and cleared the old reasons of approved reviews, and afterwards the database refused a second review.

Between running the script and finishing the deployment, a student who reviews a course a second time gets `internal_error` from the old version.

### Examples

`POST /api/v1/reviews` for course 12 a second time:

```json
{
  "status": "400",
  "message": "You have already reviewed course 12",
  "data": "review_already_exists"
}
```

`GET /api/v1/question-lecture/lectures/40?pageNum=0&pageSize=20`:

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
        "id": 8,
        "title": "When does it roll back?",
        "description": "I throw an IOException and the row is still saved.",
        "student": {
          "id": 5,
          "first_name": "An",
          "last_name": "Nguyen",
          "photo": null,
          "role": "ROLE_STUDENT"
        },
        "lecture": { "id": 40, "title": "Transactions", "section_id": 9 },
        "created_at": "30/06/2026 09:15:00",
        "updated_at": "30/06/2026 09:15:00",
        "answers": [
          {
            "id": 21,
            "content": "Only unchecked exceptions roll back by default.",
            "created_at": "01/07/2026 08:00:00",
            "updated_at": "01/07/2026 08:00:00",
            "user": {
              "id": 5,
              "first_name": "Binh",
              "last_name": "Tran",
              "photo": null,
              "role": "ROLE_INSTRUCTOR"
            }
          }
        ]
      }
    ]
  }
}
```

For `GET /api/v1/question-lecture/8`, `data` is one item of `content` above.

### Notes for planning

**Part C**

- **Rules 52 and 53:** check first, then `saveAndFlush` and turn a `DataIntegrityViolationException` into `review_already_exists`, like `CouponServiceImpl.save`. Declare the constraint in the `@Table` of `Review`, so that new databases have it too.
- **Rule 56:** `ReviewPostVM` is used for both creating and editing, so `@NotNull` on `courseId` would break clients that leave it out when editing. Split the record or use validation groups. Model `ReviewStatusPostVM` on `CourseStatusPostVM`, and add `@Valid` in the controller.
- **Students and reasons:** students can send only `UNDER_REVIEW`, so the required reason does not affect them.
- **Rule 59:** `updateReview` and `updateStatusReview` both read the review with a write lock, like `CouponRepository.findByIdForUpdate`.
- **`findFirstByStudentEmailAndCourseId...`** is still correct with only one review and needs no change.

**Part D**

- **Rule 62:** `UserGetVM` is also used in the review moderation list, so don't remove `email` from that record. Create a separate record for Q&A. Spec 015 already added `AnswerMessage`, a copy of `AnswerLecture` without the email, for the realtime message. Once `AnswerLecture` has no email either, send it directly and remove `AnswerMessage`. The format of the message stays the same.
- **Rule 64:** `lecture_id` and `question_lecture_id` are also required only when creating, like `course_id` in part C. The three controllers of `discussion` have no `@Valid` yet.
- **Rules 66 to 69:** the three lists repeat the same code, so merge it. Load one page of questions with `student` and `lecture`, then load the answers of the whole page with one query per table. Don't `JOIN FETCH` the answers together with pagination, because Hibernate would then paginate in memory.
- **Rule 68:** sort by the `LocalDateTime` of the entity before turning it into text.
- **Rule 73:** add two `RateLimitRule`s and their settings in `application.yml`. Count by the student's id, not by email, because emails can change.
- **Rule 76:** deleting a question and creating an answer both lock the question's row before their checks.
- **Logs:** `QuestionLectureServiceImpl` logs the whole question. Log only the id, because the content can now have 5,000 characters.

**Existing tests to change**

- `NoteAndReviewChangeTest` creates two reviews for the same student and course in a few places.
- `DiscussionAccessTest` reads the question list as an array.

### Done when

#### C. Course reviews

- [x] A student whose review is waiting, approved or refused gets `review_already_exists` when creating another, and the old review does not change.
- [x] That student can still review another course, and another student can still review this one.
- [x] A student who is not enrolled gets `course_not_enrolled`, and an unknown course returns `course_not_found`, as before.
- [x] Two create requests at the same time: the database has one row, and the other request gets `review_already_exists` (tested on PostgreSQL).
- [x] A `content` that is null, `""`, only spaces or 2,001 characters long returns `bad_request`, when creating and editing. 2,000 characters are saved in full, also on an old database.
- [x] Creating without `course_id` returns `bad_request`. Editing without it succeeds.
- [x] A missing `status`, or a refusal with a reason that is null, blank or 256 characters long, returns `bad_request`, and the review does not change.
- [x] A second refusal shows the new reason. After an approval, "my courses" returns a `reason` of `""`. After the student submits again, the old reason is still there, also in the moderation list.
- [x] A student edits while an admin approves: the new content is kept, and neither request returns `internal_error`.
- [x] The moderation list has the review that was just updated at the top. Paging repeats and skips nothing, also with equal `updated_at`. A `pageSize` of 0 and 51, and `pageNum=-1`, return `bad_request`.
- [x] The public list repeats and skips nothing when many reviews have the same `created_at`, in both sort directions.

#### D. Q&A

- [x] No response of the 10 Q&A APIs has an `email`, for a student, the course owner and an admin. The name, photo and `role` are still there.
- [x] The admins' review moderation list still has emails.
- [x] A blank `title` or `content`, and each field 1 character over its limit, returns `bad_request` when creating and editing. Content of 5,000 characters is saved in full, also on an old database.
- [x] A question without a `description` is saved.
- [x] Creating without `lecture_id` or `question_lecture_id` returns `bad_request`. Editing without them succeeds.
- [x] All three lists page correctly with the newest question first, and `total_elements` leaves out questions of hidden lectures.
- [x] A `pageSize` of 0 and 51, `pageNum=-1` and `pageNum=abc` return `bad_request` in all three lists.
- [x] An answer from 12/06 comes before one from 01/07, and the answers of students and staff are mixed correctly by time.
- [x] A page with 1 question and a page with 20 questions, each with 5 answers by 5 different people, run the same number of SQL queries.
- [x] `GET /question-lecture/{id}` returns the question to an enrolled student, the course owner and an admin. A student who is not enrolled, another instructor, an anonymous caller, an unknown id and a question of a hidden lecture get the right error codes.
- [x] The 11th question and the 31st answer in a row return `too_many_requests` and are not saved. A student who has used up their questions can still answer. Other students are not affected.
- [x] Requests with invalid data or without access don't use up the allowance. A staff account can answer 31 times in a row.
- [x] Deleting a question while someone answers it gives exactly one of the two results of rule 76 (tested on PostgreSQL).

#### General

- [x] The script runs twice without errors on an old database, deletes only duplicate reviews, and clears the old reasons of approved reviews.

### Impact on existing work

- **Clients that read the three question lists as arrays break after part D is deployed,** because the questions are in `data.content`.
- **Clients that use emails to tell which questions or answers are the user's own** must switch to `id` and `role`.
- **Clients that offer a new review when there already is one** get `review_already_exists`. The existing review, including its `id`, is already in "my courses".
- **The admins' moderation screen** must send a reason when refusing or taking down a review.
- **A course's rating and number of reviews can change** after the script deletes duplicates.

### Known risks, not covered

- **An admin can approve content they have not seen,** if the student edits after the admin opened the list. Spec 010 lists this risk. Rule 59 only ensures that the new content is not lost.
- **Content can contain malicious HTML.** The server stores it as entered, so clients must clean it before showing it as HTML.
- **Content with only empty HTML tags,** like `<p></p>`, does not count as blank.
- **A question with very many answers** still returns all of them at once.
- **Reviews of an unpublished course** can still be read through the public API by anyone who knows the id, as spec 009 lists.
- **Admins see no emails in the Q&A.** To contact someone, they have to look the person up elsewhere by name or id.

## Settled questions

thuan answered on 2026-12-27. Unless noted, the answer agrees with the proposal.

**Part A. Uploads and videos**

1. **Remove Cloudinary?** Yes, also for new images (rule 13). thuan first wanted to keep it and changed this on the same day.
2. **Add `software.amazon.awssdk:cloudfront` and remove `cloudinary-http44`?** Yes.
3. **When are unused videos deleted?** After 1 day, as thuan asked (rule 23).
4. **Can students upload only images, up to 5 MB?** Yes (rules 9 and 10).
5. **Do the videos on Cloudinary need to be moved?** No. thuan confirmed that they are only test data.

**Part B. Statistics and dashboard**

6. **Does the server calculate the Excel numbers, with `GET` instead of `POST`?** Yes (rules 42 to 44).
7. **Which month does revenue belong to?** The month in which the order succeeded (rule 29).
8. **When is money to be refunded left out?** As soon as the order succeeds (rule 28).
9. **Does the dashboard count only students with a verified email and approved reviews?** Yes (rules 39 and 40).
10. **Fix the best sellers in this spec too?** Yes (rule 45).

**Parts C and D. Course reviews and Q&A**

11. **What happens with a second review?** It returns an error and does not overwrite the first (rule 52).
12. **Which duplicate review is kept?** The newest. The others are deleted (rule 55). If the newest is not approved yet, the course loses that student's rating until an admin approves it.
13. **Must a review have text?** Yes, up to 2,000 characters (rule 56).
14. **Must an admin give a reason when refusing a review?** Yes (rule 56).
15. **How many questions and answers are allowed?** 10 questions and 30 answers an hour for each student (rule 73).

**After checking the spec against the code, also on 2026-12-27**

16. **Does the admins' moderation list show the refusal reason?** Yes (rule 57).
17. **Are `docs/main-flows.md` and `docs/system-design` updated?** Yes, with each part, as in spec 015.
18. **Which tests run?** The tests of the feature while coding, and the full suite once at the end of each part.
19. **In which order are the parts coded?** B, C, D, then A. Part A comes last because it needs AWS and the new website.
