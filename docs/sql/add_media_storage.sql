-- Spec 019: images and files get a row too, in the table of the videos, and admins set the storage limits.
--
-- Back up the database first. Stop the app and run it before the deployment. Running it again is safe.
--
-- If the new version was started before this script, Hibernate has already created an empty table media. The script then
-- stops without changing anything. Drop the empty table, with the foreign key from lecture to it, and run it again.

BEGIN;

DO $$
BEGIN
    IF to_regclass('public.video') IS NOT NULL THEN
        IF to_regclass('public.media') IS NOT NULL THEN
            RAISE EXCEPTION 'The tables video and media both exist';
        END IF;
        ALTER TABLE public.video RENAME TO media;
    END IF;
END $$;

ALTER TABLE public.media ADD COLUMN IF NOT EXISTS type varchar(10) NOT NULL DEFAULT 'VIDEO';
ALTER TABLE public.media ALTER COLUMN type DROP DEFAULT;
ALTER TABLE public.media ALTER COLUMN file_name DROP NOT NULL;
ALTER TABLE public.media ALTER COLUMN content_type TYPE varchar(255);

-- Hibernate creates this check with the groups that exist at that time, and does not update it for new ones.
ALTER TABLE public.setting DROP CONSTRAINT IF EXISTS setting_key_check;

COMMIT;
