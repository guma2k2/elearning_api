-- Spec 016, parts C and D: one review per student and course, and longer texts in reviews, questions and answers.
-- It permanently deletes duplicate reviews. Back up the database, and first look at the reviews that it deletes:
--
-- SELECT * FROM (
--     SELECT r.*, row_number() OVER (
--         PARTITION BY student_id, course_id ORDER BY created_at DESC NULLS LAST, id DESC) AS position
--     FROM public.review r
--     WHERE student_id IS NOT NULL AND course_id IS NOT NULL
-- ) ranked
-- WHERE position > 1;
--
-- Run it before the deployment. Running it again is safe.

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
