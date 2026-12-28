-- Spec 016, part B: when an order succeeded, and which of its courses the student already had.
-- Run it after add_instructor_payouts.sql. Run it before the deployment, and again right after it, for orders that
-- succeeded in between. Running it again is safe.

BEGIN;

ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS completed_at timestamp(6);
ALTER TABLE public.order_detail ADD COLUMN IF NOT EXISTS already_owned boolean NOT NULL DEFAULT false;

-- The time of the earnings comes first, so revenue and payouts are in the same month.
UPDATE public.orders o
SET completed_at = coalesce(
    (SELECT min(e.earned_at) FROM public.instructor_earning e
     JOIN public.order_detail od ON od.id = e.order_detail_id WHERE od.order_id = o.id),
    (SELECT max(p.pay_date) FROM public.payment p WHERE p.order_id = o.id AND p.status = 'COMPLETED'))
WHERE o.status = 'SUCCESS' AND o.completed_at IS NULL;

-- A refunded course never has an earning. Orders where that alone does not explain the refund are left to an admin.
WITH unearned AS (
    SELECT od.id, sum(od.final_price) OVER (PARTITION BY od.order_id) AS total, p.refund_amount
    FROM public.order_detail od
    JOIN public.orders o ON o.id = od.order_id AND o.status = 'SUCCESS'
    JOIN public.payment p ON p.order_id = o.id AND p.status = 'COMPLETED' AND p.refund_amount > 0
    WHERE od.final_price > 0
      AND NOT EXISTS (SELECT 1 FROM public.instructor_earning e WHERE e.order_detail_id = od.id)
)
UPDATE public.order_detail od
SET already_owned = true
FROM unearned
WHERE od.id = unearned.id AND unearned.total = unearned.refund_amount AND NOT od.already_owned;

COMMIT;

-- Then run this query. It must return 0 rows. Correct completed_at or already_owned of the orders it finds by hand,
-- because it is not stored which of their courses was refunded, or when they succeeded:
--
-- SELECT o.id, o.completed_at, p.amount, p.refund_amount,
--        coalesce(sum(od.final_price) FILTER (WHERE od.already_owned), 0) AS marked
-- FROM public.orders o
-- LEFT JOIN public.payment p ON p.order_id = o.id AND p.status = 'COMPLETED'
-- JOIN public.order_detail od ON od.order_id = o.id
-- WHERE o.status = 'SUCCESS'
-- GROUP BY o.id, p.id
-- HAVING o.completed_at IS NULL
--     OR coalesce(sum(od.final_price) FILTER (WHERE od.already_owned), 0) <> coalesce(p.refund_amount, 0);
