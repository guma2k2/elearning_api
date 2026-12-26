-- Drops the token version of students, which login sessions replaced (spec 005).
--
-- Run this only after deploying the version with login sessions.
-- Older versions need the column and add it again on startup (ddl-auto: update).
--
-- Run with "psql -v ON_ERROR_STOP=1 -f <this file>".

BEGIN;

ALTER TABLE public.student DROP COLUMN IF EXISTS token_version;

COMMIT;
