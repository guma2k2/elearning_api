-- Adds the type of a question. Run it before deploying the new version, because the old version also works with it.
-- Run it again after deploying, to classify the questions that were created in between.
BEGIN;

ALTER TABLE public.question
    ADD COLUMN IF NOT EXISTS type varchar(255) NOT NULL DEFAULT 'SINGLE_CHOICE';

UPDATE public.question SET type = 'MULTIPLE_CHOICE'
WHERE type = 'SINGLE_CHOICE'
  AND id IN (SELECT question_id FROM public.answer
             WHERE correct GROUP BY question_id HAVING count(*) > 1);

COMMIT;
