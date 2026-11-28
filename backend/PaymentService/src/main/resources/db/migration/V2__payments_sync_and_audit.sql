-- Safe additive migration for Feasto PaymentService
ALTER TABLE public.payments
    ADD COLUMN IF NOT EXISTS version BIGINT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS order_synced BOOLEAN DEFAULT TRUE;

UPDATE public.payments SET version = 0 WHERE version IS NULL;
UPDATE public.payments SET order_synced = TRUE WHERE order_synced IS NULL;

