-- Lets course and lecture content hold more text than before. Run it before deploying the new version, because
-- ddl-auto does not change column types. The old version also works with it, and running it again is safe.
BEGIN;

ALTER TABLE public.course ALTER COLUMN description TYPE text;
ALTER TABLE public.lecture ALTER COLUMN lecture_details TYPE text;
ALTER TABLE public.quiz ALTER COLUMN description TYPE text;
ALTER TABLE public.question ALTER COLUMN title TYPE text;
ALTER TABLE public.answer ALTER COLUMN answer_text TYPE text;
ALTER TABLE public.answer ALTER COLUMN reason TYPE text;

COMMIT;
