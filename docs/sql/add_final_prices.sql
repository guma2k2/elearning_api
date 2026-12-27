-- Spec 011: final prices of orders, expiry of payments and limits of coupons.
-- Run it before the deployment, and again right after it. Running it again is safe.
--
-- First run these queries. All of them must return 0 rows. Fix the rows by hand otherwise. For the last one, ask VNPay
-- whether the student paid: see "Data" in docs/specs/011-coupons-and-promotions.md.
--
-- SELECT id, code, discount_percent FROM public.coupon WHERE discount_percent NOT BETWEEN 1 AND 100;
-- SELECT id, name, discount_percent FROM public.promotion WHERE discount_percent NOT BETWEEN 1 AND 100;
-- SELECT upper(trim(code)), count(*) FROM public.coupon GROUP BY 1 HAVING count(*) > 1;
-- SELECT o.id AS order_id, o.coupon_id, p.id AS payment_id, p.amount, p.bank_tran_no
-- FROM public.orders o JOIN public.payment p ON p.order_id = o.id
-- WHERE o.status = 'PENDING' AND p.status IS NULL ORDER BY o.id;

BEGIN;

ALTER TABLE public.order_detail ADD COLUMN IF NOT EXISTS final_price bigint;
ALTER TABLE public.payment ADD COLUMN IF NOT EXISTS expires_at timestamp(6);
ALTER TABLE public.coupon ADD COLUMN IF NOT EXISTS max_uses integer;

-- Payments without txn_ref are from the old payment flow, which stored the amount times 100.
WITH paid AS (
    SELECT DISTINCT ON (order_id) order_id,
           CASE WHEN txn_ref IS NULL THEN amount / 100 ELSE amount END AS amount
    FROM public.payment
    ORDER BY order_id, id DESC
), line AS (
    SELECT id, order_id, coalesce(price, 0) AS price,
           sum(coalesce(price, 0)) OVER (PARTITION BY order_id ORDER BY id) AS running,
           sum(coalesce(price, 0)) OVER (PARTITION BY order_id) AS total
    FROM public.order_detail
)
UPDATE public.order_detail od
SET final_price = greatest(0, CASE
    WHEN line.total = 0 THEN 0
    WHEN paid.amount IS NOT NULL THEN
        floor(paid.amount * line.running / line.total)
        - floor(paid.amount * (line.running - line.price) / line.total)
    ELSE line.price - floor(line.price * coalesce(c.discount_percent, 0) / 100)
END)
FROM line
JOIN public.orders o ON o.id = line.order_id
LEFT JOIN paid ON paid.order_id = line.order_id
LEFT JOIN public.coupon c ON c.id = o.coupon_id
WHERE od.id = line.id AND od.final_price IS NULL;

UPDATE public.payment
SET expires_at = (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') + interval '15 minutes'
WHERE status = 'PENDING' AND expires_at IS NULL;

UPDATE public.orders o
SET status = 'FAILURE', reason_failed = 'Expired'
WHERE o.status = 'PENDING'
  AND NOT EXISTS (SELECT 1 FROM public.payment p WHERE p.order_id = o.id);

UPDATE public.coupon SET code = upper(trim(code)) WHERE code <> upper(trim(code));

ALTER TABLE public.coupon DROP CONSTRAINT IF EXISTS ck_coupon_discount_percent;
ALTER TABLE public.coupon ADD CONSTRAINT ck_coupon_discount_percent CHECK (discount_percent BETWEEN 1 AND 100);
ALTER TABLE public.promotion DROP CONSTRAINT IF EXISTS ck_promotion_discount_percent;
ALTER TABLE public.promotion ADD CONSTRAINT ck_promotion_discount_percent CHECK (discount_percent BETWEEN 1 AND 100);

COMMIT;
