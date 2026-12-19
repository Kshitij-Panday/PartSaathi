-- Apply once to the existing account table before upgrading the API.
-- Null contact values remain valid for legacy accounts and invitation redemption.
BEGIN;
SET LOCAL lock_timeout = '5s';
ALTER TABLE public.auth_accounts
  ADD COLUMN email varchar(254) UNIQUE,
  ADD COLUMN mobile varchar(16) UNIQUE;
COMMIT;
