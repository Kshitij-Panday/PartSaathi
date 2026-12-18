-- Run once on the intended database before deploying the integration API.
-- Historical orders stay untracked. The previous application ignores this column.
BEGIN;
SET LOCAL lock_timeout = '5s';
ALTER TABLE public.sos_requests
  ADD COLUMN IF NOT EXISTS delivery_started_at timestamp with time zone;
COMMIT;
