-- Spec 012: reviews of payments, checks with VNPay, why an order failed, students of payments, and cart rows.
-- Run it after change_order_ids_to_uuid.sql. Run it before the deployment, and again right after it, to fill the
-- student_id and failure_code of orders that changed in between. Running it again is safe.
--
-- First run this query and check the orders it finds by hand, because their status does not match their payment and
-- admins can no longer correct it through the API.
--
-- SELECT o.id, o.status, p.status AS payment_status
-- FROM public.orders o
-- LEFT JOIN public.payment p ON p.order_id = o.id
-- WHERE (o.status = 'SUCCESS' AND (p.id IS NULL OR (p.txn_ref IS NOT NULL AND p.status <> 'COMPLETED')))
--    OR (o.status <> 'SUCCESS' AND p.status = 'COMPLETED');

BEGIN;

ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS student_id bigint;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS link_created_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS result_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS last_check_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS check_count integer NOT NULL DEFAULT 0;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS review_reason varchar(30);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_by bigint;

UPDATE public.payment p
SET student_id = o.student_id
FROM public.orders o
WHERE o.id = p.order_id AND p.student_id IS NULL;

ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS failure_code varchar(30);

UPDATE public.orders
SET failure_code = CASE
    WHEN reason_failed LIKE 'Replaced by order %' THEN 'REPLACED'
    WHEN reason_failed = 'Expired' THEN 'EXPIRED'
    WHEN coalesce(reason_failed, '') IN ('', 'Transaction unsuccessful') THEN 'PAYMENT_FAILED'
    ELSE 'CANCELLED_BY_ADMIN'
END
WHERE status = 'FAILURE' AND failure_code IS NULL;

-- Keeps the oldest row of each course. It stays in the cart if any of the copies was not "buy later".
UPDATE public.cart c
SET buy_later = false
WHERE c.buy_later AND EXISTS (
    SELECT 1 FROM public.cart d
    WHERE d.student_id = c.student_id AND d.course_id = c.course_id AND NOT d.buy_later);

DELETE FROM public.cart c
USING public.cart d
WHERE d.student_id = c.student_id AND d.course_id = c.course_id AND d.id < c.id;

ALTER TABLE public.cart DROP CONSTRAINT IF EXISTS uk_cart_student_course;
ALTER TABLE public.cart ADD CONSTRAINT uk_cart_student_course UNIQUE (student_id, course_id);

COMMIT;

-- Once the new version runs well, remove the old column. Not earlier, because the old version needs it after a rollback:
-- ALTER TABLE public.payment DROP COLUMN IF EXISTS student_email;
