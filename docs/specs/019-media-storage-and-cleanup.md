# 019: Storage limit for all media, video size and removal of unused files

**Status:** Approved by thuan on 2026-12-31, including the 6 answers under "Settled questions". Coded on the branch `features/media-storage-and-cleanup`
**Modules:** `media`, `common`, `identity`, `course`, `discussion`, `learning`, `review`
**Related:** "Rule 016-3" means rule 3 of `docs/specs/016-media-statistics-reviews-and-qa.md`. This spec replaces rule 016-3 (2 GB per video, set by an environment variable), extends rules 016-23 to 016-26 (removal of unused videos) to images and files, and closes the risk "The total storage is not limited" of that spec. The setting follows `docs/specs/008-system-settings.md`.

| API | Endpoint | Who | Change |
|---|---|---|---|
| View the limits and the storage in use | `GET /api/v1/admin/settings/media-storage` | Instructors, admins | **New** |
| Change the limits | `PUT /api/v1/admin/settings/media-storage` | Admins | **New** |
| Get a video upload link | `POST /api/v1/admin/videos` | Instructors, admins | New size limit, can return `media_storage_full` |
| Upload an image or file | `POST /api/v1/medias` | Logged-in accounts | Is counted, can return `media_storage_full` |
| Get an upload link for an image or file | `POST /api/v1/medias/presigned-upload` | Logged-in accounts | Is counted, can return `media_storage_full` |
| Delete an image or file | `DELETE /api/v1/medias/{id}` | Admins | Also frees its space |

## Context

- **The total is not limited today.** People can upload until S3 costs more than planned.
- **One video can have up to 2 GB.** `MEDIA_VIDEO_MAX_SIZE` sets this, so a change needs a restart.
- **Only videos have a table.** Nothing is saved about an image or file when it is uploaded, so the system knows neither their sizes nor which ones exist.
- **Only unused videos are removed,** after about 1 day. Images and files stay on S3 until an admin deletes them.
- **Images are used through links.** `course.image_id`, `student.photo` and `user.photo` store a full URL. They can also hold a link to another website, such as a Google photo.
- **No field stores a file such as a PDF.** Its link can only be pasted into a text.

## Decisions so far

- One total limit of 50 GB covers videos, images and files together.
- Admins change the total limit and the video size with an API. Images stay at 5 MB and files at 100 MB.
- When the storage is full, every upload is refused, including profile photos.
- Unused images and files are removed too. A link in a text counts as use.
- Images and files that are already on S3 are left alone: they are not counted and not removed.
- An upload counts until its file is deleted, including unfinished uploads and unused files.
- Instructors and admins see the storage in use. There is no warning notification.

## Terms

- **Media:** a video, image or file. **File** in this spec means an upload of the type `FILE`, such as a PDF.
- **Old file:** an image or file uploaded before this deployment. It has no row in the database.
- **Total limit:** the most storage that all media of the project may use together. It is not a limit per person.
- **Storage in use:** the sum of the sizes of all media with a row in the database, whatever their state. Old files are not part of it.
- **Unused:** nothing in "What counts as use" refers to it.
- **MB and GB:** 1 MB is 1,048,576 bytes and 1 GB is 1,024 MB, as in the existing limits.

## Do

- Save a row with the size and type of every new upload, in one table for all media.
- Check the total limit before every upload, also when several arrive at the same moment.
- Let admins change the limits and see the storage in use.
- Remove unused images and files with the same job that removes unused videos.
- Make a test fail when someone adds a text field and forgets the cleanup.
- Remove `MEDIA_VIDEO_MAX_SIZE`, so that the limit is set in one place only.
- Update `README.md` and the `api-reference.md`, `erd.md` and `frontend-integration.md` in `docs/system-design`.

## Don't

- Don't count, import or remove old files.
- Don't add a limit per person or per course.
- Don't make the limits for images and files adjustable.
- Don't delete or block existing videos because of the new limits.
- Don't make videos public or images private. They stay in separate folders on S3.
- Don't store who uploaded an image or file. No rule needs it.
- Don't check that a link saved in a photo, course image or text still works.
- Don't notify anyone when the storage is nearly full.
- Don't change the website.
- Don't add dependencies to `pom.xml`.

## Rules

### A. The setting (`media_storage`)

| Field | Default | Limits |
|---|---|---|
| `max_total_gb` | `50` | Whole number, 1 to 10240 (10 TB) |
| `max_video_mb` | `250` | Whole number, 1 to 5120 (5 GB), and not more than `max_total_gb` |

1. Instructors and admins can view the setting. Only admins can change it. Other logged-in accounts get `unauthorized`. Callers who are not logged in get `unauthenticated`.
2. Until an admin saves the setting for the first time, the default values apply, and the view API returns them.
3. A change must contain both fields. A missing field, a null field or a value outside its limits returns `bad_request`, and nothing is saved. The same applies when `max_video_mb` is larger than the total limit.
4. Both APIs return the two limits and `used_bytes`, the storage in use. `used_bytes` cannot be changed.
5. New limits apply from the next upload, without a restart. The time and the id of the admin are recorded.
6. If two admins save at once, the last save wins and neither gets `internal_error`.

### B. Uploads

7. A video larger than `max_video_mb` returns `max_upload_size_exceeded`. Exactly the limit is accepted. Images and files keep their limits of 5 MB and 100 MB.
8. If the storage in use plus the new upload is more than the total limit, the response is `media_storage_full`. Exactly the total limit is accepted.
9. Rule 8 applies to all three upload APIs, all types and all roles.
10. The total limit is checked last, after the existing checks of the number of uploads, type, role and size.
11. A refused upload takes no space, creates no row and sends nothing to S3.
12. An accepted upload takes its space at once, before the file is on S3.
13. When several uploads arrive at once, the accepted ones together never exceed the total limit.
14. When S3 fails during `POST /medias`, the response is `media_upload_failed`, as today. The space is freed by the cleanup, because the file may have reached S3 anyway.
15. The total limit can be set below the storage in use. Nothing is deleted because of it, and new uploads are refused until there is space again. Lowering a limit does not affect upload links that were already given out, and `complete` does not check the limits again.
16. Videos larger than the new limit can still be watched and put into lectures.

### C. What counts as use

17. A video is used by a lecture that is not deleted, as today.
18. An image or file is used when its id appears anywhere in one of these fields. This covers a pasted link, a download link and HTML.

| Module | Fields |
|---|---|
| `identity` | `photo` of students and staff, `headline` of staff |
| `course` | Course: image, title, headline, objectives, requirements, target audiences, description, reason for refusal |
| `course` | Category: name, description |
| `course` | Section: title, objective. Lecture: title, details |
| `course` | Quiz: title, description. Question: title. Answer: text, reason |
| `discussion` | Lecture questions: title, description. Answers of students and staff: content |
| `learning` | Notes: content |
| `review` | Reviews: content, reason for refusal |

19. Deleted sections, lectures and quizzes, with the questions and answers of those quizzes, do not count, because nobody can see or restore them.
20. Content that is only hidden does count: courses that are not on sale, hidden categories and reviews, and deactivated accounts. It can become visible again.
21. The id of a video in a text does not count as use, because the video cannot be opened that way.

### D. Removing unused media

22. Every hour, the system looks for media that have been unused for 1 day without a break, and deletes the file and its row. This includes unfinished uploads.
23. Media used again within that time are not deleted, and the next count starts from zero.
24. Use is checked again directly before the deletion starts.
25. Old files are never removed by the job, also when nothing uses them.
26. When S3 fails to delete a file, it still counts, the error is logged and the next run tries again. A failure with one file does not stop the others.
27. If the check for use fails in any module, that run deletes nothing.
28. When an admin deletes an image or file with `DELETE /medias/{id}`, its row is removed too and the space is free at once. If S3 fails, the row stays and the response is `media_upload_failed`. An old file can be deleted as today. An id that is not a UUID now returns `bad_request`.
29. `DELETE /medias/{id}` with the id of a video deletes neither the video nor its row. The response stays as today.

### E. One table for all media

30. The video APIs and lectures only accept media of the type `VIDEO`. The id of an image or file returns `video_not_found`.
31. Existing videos keep their id, state and lectures.

### Errors

Errors keep the project format: HTTP 200, with the error status in `status` and the code in `data`.

| Code | `status` | Message | New |
|---|---|---|---|
| `media_storage_full` | `"400"` | `There is not enough storage left for this file` | Yes, also in Vietnamese |
| `max_upload_size_exceeded` | `"400"` | `Maximum upload size exceeded` | No |

## Data

The table `video` becomes `media`:

| Column | Change |
|---|---|
| `type` | **New**, not null: `VIDEO`, `IMAGE` or `FILE`. Existing rows get `VIDEO` |
| `file_name` | Can be null. Only filled for videos, because nothing needs the name of an image or file |
| `content_type` | Longer, up to 255 characters, because files can have long types |
| `uploaded_by`, `uploaded_at` | Unchanged. Only filled for videos |
| `size_bytes`, `unused_since`, `deleted_at` | Unchanged, now for all types |

The limits are a row in `setting` with the key `MEDIA_STORAGE`.

**`docs/sql/add_media_storage.sql`:** back up the database, stop the app and run the script before the deployment. Otherwise Hibernate creates an empty `media` table next to `video`. The script must be safe to run twice. It:

1. Renames `video` to `media`. The foreign key of `lecture.video_id` follows by itself.
2. Changes the columns as above.
3. Drops `setting_key_check`, because this check may refuse the new setting group.

## Examples

`PUT /api/v1/admin/settings/media-storage`:

```json
{ "max_total_gb": 50, "max_video_mb": 250 }
```

Response, also of `GET`:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "max_total_gb": 50,
    "max_video_mb": 250,
    "used_bytes": 13314398617
  }
}
```

An upload when the storage is full:

```json
{
  "status": "400",
  "message": "There is not enough storage left for this file",
  "data": "media_storage_full"
}
```

## Plan notes

- **Rule 13:** reading the sum and saving the row must be one short transaction with a lock. A new upload has no row to lock yet, so use `pg_advisory_xact_lock`, as in `CourseRepository.lockTitlesAndSlugs`, and read the sum after taking the lock. No transaction may be open during a call to S3.
- **Finding use:** `VideoUsage` is an interface in `media` that `course` implements. Do the same for images and files, with one implementation per module. `discussion`, `learning` and `review` must be allowed to use `media`. `identity` cannot, because `media` already uses `identity`, so `media` asks `identity` for the photos and headlines through a service.
- **Forgotten fields:** a test goes through all text fields of all entities. Each must be in the table of rule 18 or in a list of fields that are left out on purpose.
- **Old files:** the job starts from the rows in `media`, not from a list of S3, so it cannot touch them.
- **`EMediaType`:** a new value `VIDEO` must not make `type=VIDEO` valid in the two upload APIs for images and files (rule 016-11).
- **Large values:** the sum and the converted limits need `long`.
- **Configuration:** remove `media.video.max-size`. Rename `unused-video-removal` to match its new task.

## Done when

**Setting**

- [x] Without a saved setting, `GET` returns 50, 250 and the storage in use, which is 0 without media.
- [x] After a `PUT`, the next upload follows the new limits without a restart. The id of the admin is stored.
- [x] A missing field, null, 0, a negative number, 10241 GB, 5121 MB and a video size above the total limit (1 GB with 1025 MB) return `bad_request`, and the saved limits do not change. 1 GB with 1024 MB is accepted.
- [x] Instructors can view the setting, but get `unauthorized` when they change it. Students get `unauthorized` for both. Without a login the response is `unauthenticated`.
- [x] Two first saves at the same time both succeed, and one row remains (PostgreSQL).

**Limits**

- [x] With the default values, a video of exactly 262,144,000 bytes is accepted, and one more byte returns `max_upload_size_exceeded`.
- [x] An image of 5 MB and a file of 100 MB are accepted, and one more byte is refused, as today.
- [x] For each of the three upload APIs: filling the total exactly is accepted, and one more byte returns `media_storage_full`.
- [x] Students, instructors and admins are all refused when the storage is full.
- [x] An upload that breaks its size limit and the total limit returns `max_upload_size_exceeded`.
- [x] A refused upload creates no row and does not call S3.
- [x] Videos, images, files, unfinished uploads and files that S3 failed to delete all count in `used_bytes`.
- [x] When S3 fails in `POST /medias`, the response is `media_upload_failed`, and a later run frees the space.
- [x] After the total limit is set below the storage in use, no used media are deleted and new uploads return `media_storage_full`.
- [x] After the limits are lowered, `complete` still succeeds for an upload that has started, and a larger video can still be watched and put into a lecture.

**Removal**

- [x] For each field in rule 18: an image linked there is kept, and is removed 1 day after the link is gone.
- [x] A PDF linked in a lecture is kept, both as a direct link and as an encoded download link.
- [x] An image linked only in a deleted lecture, section or quiz is removed. One in a hidden course, category or review, or of a deactivated account, is kept.
- [x] An image used in two places is kept until both links are gone.
- [x] Media unused for less than 1 day are kept. Media used again start a new count.
- [x] An old file and a link to another website do not break the job, and no old file is deleted.
- [x] When S3 fails for one file, the others are still deleted, and that one is deleted by a later run.
- [x] When the check for use fails in one module, nothing is deleted.
- [x] After a removal, `used_bytes` is lower and an upload that was refused before is accepted.
- [x] The test for forgotten fields fails when a text field is in neither list.
- [x] `DELETE /medias/{id}` lowers `used_bytes` at once, still works for an old file, and does not touch a video.

**Concurrency (PostgreSQL)**

- [x] With space left for one upload, 10 uploads of mixed types at the same time give exactly 1 success and 9 times `media_storage_full`.
- [x] With space left for all of them, 10 uploads at the same time all succeed.
- [x] A link saved after an image was found unused, but before the check of rule 24, keeps the image.
- [x] A video put into a lecture during its removal behaves as in spec 016: either it stays, or the response is `video_not_found`.

**Table and script**

- [x] The script keeps all videos with their lectures, also when it runs twice. The new setting group can be saved afterwards.
- [x] The id of an image returns `video_not_found` in `complete` and in a lecture.
- [x] `type=VIDEO` is still refused by both upload APIs for images and files.

**All**

- [x] The new error and validation messages are in Vietnamese with `Accept-Language: vi`.
- [x] `MEDIA_VIDEO_MAX_SIZE` is no longer in the code, the configuration or `README.md`, and the documents describe the new behavior.
- [x] The test classes created or updated for this spec, and `ModulithStructureTest`, pass.

## Impact on existing work

- **Videos over 250 MB are refused after the deployment.** Instructors have to compress them or split the lecture.
- **Images and files must be used within 1 day.** Someone who uploads an image and saves the form later than that gets a broken link and has to upload it again.
- **Links used only outside this system are not seen.** An image or PDF that is only linked in an email or on another website is removed.
- **The website** has to change its 2 GB check and show `media_storage_full`, also for profile photos and course images.
- **A server that sets `MEDIA_VIDEO_MAX_SIZE`** ignores it after the deployment.
- **The deployment needs a stop of the app,** and going back to the old version needs the table renamed back.

## Settled questions

thuan agreed to all proposals.

1. **What are the highest values an admin may set?** 10 TB in total and 5 GB per video. S3 does not accept more than 5 GB in one upload.
2. **May an admin set the total limit below the storage in use?** Yes (rule 15).
3. **May the video size be larger than the total limit?** No (rule 3), because such a video could never be uploaded.
4. **How do instructors learn the video size limit?** They can read the setting (rule 1, changed later on 2026-12-31). The error does not name the limit.
5. **How long are unused images and files kept?** 1 day, as for videos (rule 22).
6. **Should admins see the storage in use per type?** No, only the total in `used_bytes`.

## Known risks, not covered

- **`used_bytes` is lower than the real storage on S3,** because old files are not counted. The S3 bill can therefore go above 50 GB.
- **One person can use up all the space,** now also a student. Even without uploading a file, upload links reserve space for about 1 day: about 204 links for videos of 250 MB fill 50 GB. The limit of 60 uploads per hour only slows this down. A student can reserve about 7 GB per day with images. The effect is larger than before, because a full storage also blocks profile photos.
- **A link saved in the moment between the last check and the deletion** ends up broken. This window is very short.
- **A removed image can still open for up to 1 day** from the cache of CloudFront or a browser.
- **Anyone who can write a text can keep a file** by pasting its link, for example into a note.
- **The job reads all text fields every hour.** This is fine for the current size, but slows down as the content grows.
