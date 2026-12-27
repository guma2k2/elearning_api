-- Spec 012: reviews of payments, checks with VNPay, and why an order failed.
-- Run it after change_order_ids_to_uuid.sql. Run it before the deployment, and again right after it, to fill the
-- failure_code of orders that failed in between. Running it again is safe.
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

ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS link_created_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS result_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS last_check_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS check_count integer NOT NULL DEFAULT 0;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS review_reason varchar(30);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_at timestamp(6);
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS reviewed_by bigint;

ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS failure_code varchar(30);

UPDATE public.orders
SET failure_code = CASE
    WHEN reason_failed LIKE 'Replaced by order %' THEN 'REPLACED'
    WHEN reason_failed = 'Expired' THEN 'EXPIRED'
    WHEN coalesce(reason_failed, '') IN ('', 'Transaction unsuccessful') THEN 'PAYMENT_FAILED'
    ELSE 'CANCELLED_BY_ADMIN'
END
WHERE status = 'FAILURE' AND failure_code IS NULL;

COMMIT;
