-- Drops the tables of the removed topics (spec 009).
--
-- Back up the database first: all topics are permanently deleted.
-- Run this right after deploying the version without topics. Until then,
-- deleting a category that still has topics fails.
--
-- There is no way back to an older version without the backup: it would
-- create empty tables again, and every course would disappear from the lists.
--
-- Run with "psql -v ON_ERROR_STOP=1 -f <this file>". Running it again is safe.

BEGIN;

ALTER TABLE public.course DROP COLUMN IF EXISTS topic_id;
DROP TABLE IF EXISTS public.category_topic;
DROP TABLE IF EXISTS public.topic;

COMMIT;
