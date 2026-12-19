# Registration contacts and demo payment review

## Upgrading an existing database

The [submitted release](../README.md) includes PR #12. This procedure is for older databases only. Schemas at `1d528eb` without contact columns need [002-registration-contacts.sql](sql/002-registration-contacts.sql) before the new API starts. Fresh development schemas get both columns at table creation. This change has no automatic production migration or new environment variables.

1. Obtain owner approval for the database and release window. Keep auto-deploy off. Verify the Neon branch, direct host, role and database, then make a fresh private backup and rehearse the restore using [the backup procedure](pre-submission.md#upgrade-after-approval). Skip the previous delivery migration on already upgraded databases.
2. Record the account and seller counts. Check the columns and constraints below. If both columns and unique constraints exist with the expected definitions, skip the migration. Stop on partial or unexpected definitions.
3. Only when both columns are absent, run the complete file once in the intended database. From a verified TLS session at the repository root use `psql -X -w -v ON_ERROR_STOP=1 -f docs/sql/002-registration-contacts.sql`. The transaction adds two nullable columns with unique constraints. It takes an exclusive lock and builds indexes. The five-second timeout limits each lock wait. Stop on error.
4. Recheck counts, nullable types and both constraints before deploying. Existing users retain NULL contacts. Never backfill details from seller names or WhatsApp bindings.

```sql
SELECT current_database(), current_user,
       (SELECT count(*) FROM public.auth_accounts) AS accounts,
       (SELECT count(*) FROM public.sellers) AS sellers;
SELECT column_name, character_maximum_length, is_nullable
FROM information_schema.columns
WHERE table_schema='public' AND table_name='auth_accounts'
  AND column_name IN ('email','mobile');
SELECT pg_get_constraintdef(oid) FROM pg_constraint
WHERE conrelid='public.auth_accounts'::regclass AND contype='u';
```

Expect nullable varchar lengths 254 and 16 for email and mobile respectively, with separate UNIQUE constraints. After approval release the backend first, verify readiness and an existing login, then release the matching frontend. To roll back, restore the previous app revision and retain both nullable columns. Use synthetic data in demos.

## Registration and privacy

`POST /auth/register` accepts optional `email` and `mobile`. Omitted or blank fields become NULL. The server trims and lowercases email, checks a conventional ASCII mailbox and domain, and stores international mobile numbers with a leading plus and 8–15 digits after removing spaces and hyphens. This checks format only. These values grant no roles, recovery rights or WhatsApp permissions.

The normalized values are stored in the account table as readable text. Restrict database and backup access, retain verified TLS, and keep request bodies and SQL parameters out of logs. The API returns the same session fields as before. Sign-in still uses username and password. Technician invitation redemption is separate.

## Buyer review

When an inventory-backed offer wins, the SOS response includes the accepted match number and available catalogue metadata on the winning offer. The name comes from the matching inventory description or falls back to manufacturer and category. The quoted amount comes from the accepted reply. The buyer tab stores only the pending request ID for this screen and re-fetches authorized details after refresh. A tab without storage can still continue, but may reopen directly on tracking after refresh.

Confirmation only dismisses the review. It never posts a payment or resubmits acceptance. The simulated trip starts at acceptance. Suppliers continue to see it immediately. Repairs and older orders without a delivery start do not prompt for a demo payment.

## Password recovery is deferred

There is no reset endpoint, verified email channel or configured mail provider. Before enabling recovery, follow the [OWASP recovery guidance](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).

- Verify address ownership first, including a secure enrollment path for legacy accounts. Configure a verified sender, trusted HTTPS frontend URL and mail provider through backend environment settings and secret storage.
- Return a uniform response with comparable timing for all reset requests. Throttle by account and source, and send asynchronously. Keep raw tokens out of logs, analytics and referrers.
- Generate a fresh 32-byte token with SecureRandom. Persist only its digest, account association, expiration and consumption state. Give the link a short lifetime and revoke previous tokens.
- Atomically consume an unexpired token once, change the password with the existing salted PBKDF2 implementation, invalidate all sessions for the account and require a fresh login. The current per-session logout cannot revoke every session by itself.
- Test real email receipt with authorized test credentials, expired and replayed links, concurrent use, delivery failure, throttling, password changes and session revocation before enabling the feature.
