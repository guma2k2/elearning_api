-- Spec 012, part G: orders and payments get UUID ids. See docs/specs/012-cart-order-payment-fixes.md.
--
-- The old version does not work with the new ids, and the new version does not work with the old ones. So stop the
-- server, back up the database, run this script, and then start the new version. Going back needs the backup.
--
-- DELETES all orders, order details and payments. Back up the database and stop the app first.
-- Running it again changes nothing, because it stops once orders.id is a uuid.
DO $$
BEGIN
    IF (SELECT data_type FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'orders' AND column_name = 'id') = 'uuid' THEN
        RAISE NOTICE 'The ids are already uuid, nothing to do';
        RETURN;
    END IF;

    -- Stored events hold numeric order ids, which the new version cannot read.
    DELETE FROM public.event_publication
    WHERE event_type IN (
        'com.backend.elearning.payment.api.PaymentCompletedEvent',
        'com.backend.elearning.payment.api.PaymentFailedEvent',
        'com.backend.elearning.order.api.OrderCompletedEvent');

    DELETE FROM public.payment;
    DELETE FROM public.order_detail;
    DELETE FROM public.orders;

    -- CASCADE drops the foreign keys that point to orders.id. They are added again below.
    ALTER TABLE public.orders DROP CONSTRAINT orders_pkey CASCADE;
    ALTER TABLE public.payment DROP CONSTRAINT payment_pkey;

    ALTER TABLE public.orders ALTER COLUMN id DROP IDENTITY IF EXISTS;
    ALTER TABLE public.orders ALTER COLUMN id DROP DEFAULT;
    ALTER TABLE public.payment ALTER COLUMN id DROP IDENTITY IF EXISTS;
    ALTER TABLE public.payment ALTER COLUMN id DROP DEFAULT;
    DROP SEQUENCE IF EXISTS public.orders_id_seq;
    DROP SEQUENCE IF EXISTS public.payment_id_seq;

    -- The tables are empty, so USING only satisfies PostgreSQL and converts no row.
    ALTER TABLE public.orders ALTER COLUMN id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.payment ALTER COLUMN id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.payment ALTER COLUMN order_id TYPE uuid USING NULL::uuid;
    ALTER TABLE public.order_detail ALTER COLUMN order_id TYPE uuid USING NULL::uuid;

    ALTER TABLE public.orders ADD CONSTRAINT orders_pkey PRIMARY KEY (id);
    ALTER TABLE public.payment ADD CONSTRAINT payment_pkey PRIMARY KEY (id);
    ALTER TABLE public.order_detail ADD CONSTRAINT fk_order_detail_order
        FOREIGN KEY (order_id) REFERENCES public.orders (id);
    ALTER TABLE public.payment ADD CONSTRAINT fk_payment_order
        FOREIGN KEY (order_id) REFERENCES public.orders (id);
END $$;
