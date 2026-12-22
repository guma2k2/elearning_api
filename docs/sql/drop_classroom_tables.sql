-- Drops the tables of the removed Virtual Classroom feature.
--
-- Back up the database first: all classroom data is permanently deleted.
-- Run this only after deploying a version without the classroom module;
-- older versions recreate these tables on startup (ddl-auto: update).
--
-- No CASCADE on purpose: if anything else depends on these tables,
-- the script fails. Run with "psql -v ON_ERROR_STOP=1 -f <this file>".

BEGIN;

DROP TABLE IF EXISTS public.student_exercise;
DROP TABLE IF EXISTS public.exercise_file;
DROP TABLE IF EXISTS public.exercise;
DROP TABLE IF EXISTS public.reference_file;
DROP TABLE IF EXISTS public.reference;
DROP TABLE IF EXISTS public.meeting;
DROP TABLE IF EXISTS public.review_classroom;
DROP TABLE IF EXISTS public.classroom;

COMMIT;
