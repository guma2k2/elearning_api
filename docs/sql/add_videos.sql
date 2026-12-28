-- Spec 016, part A: lecture videos are stored on S3 and named by an id.
--
-- Back up the database first. Stop the app and run it before the deployment. Running it again is safe.
--
-- The old links move to lecture.old_video_url, which the app does not read. Once everything works, drop that column
-- and delete the old videos by hand in the Cloudinary console. Until then the old links can still be watched.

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
