-- Gives every course its own slug that works in a path, and keeps it that way. Run it before deploying the new version.
-- Only duplicate, empty or broken slugs change, and running it again changes nothing.
-- Until the deployment, the old version returns internal_error for a new course whose slug is taken.
BEGIN;

WITH ranked AS (
    SELECT id, slug, row_number() OVER (PARTITION BY slug ORDER BY id) AS position
    FROM public.course
), cleaned AS (
    SELECT id, trim(BOTH '-' FROM regexp_replace(
        regexp_replace(normalize(replace(lower(coalesce(slug, '')), 'đ', 'd'), NFD), '[\u0300-\u036f]', '', 'g'),
        '[^a-z0-9]+', '-', 'g')) AS base
    FROM ranked
    WHERE position > 1 OR slug IS NULL OR slug = '' OR slug ~ '[/\\?#%;]'
)
UPDATE public.course c
SET slug = CASE WHEN cleaned.base = '' THEN 'course' ELSE cleaned.base END || '-' || c.id
FROM cleaned WHERE cleaned.id = c.id;

ALTER TABLE public.course DROP CONSTRAINT IF EXISTS uk_course_slug;
ALTER TABLE public.course ADD CONSTRAINT uk_course_slug UNIQUE (slug);

COMMIT;
