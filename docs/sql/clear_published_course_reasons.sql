-- Clears old refusal reasons from courses on sale. Run it once after deploying the new version. Running it again is safe.
BEGIN;

UPDATE public.course SET reason_refused = NULL
WHERE status = 'PUBLISHED' AND reason_refused IS NOT NULL;

COMMIT;
