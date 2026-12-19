# Delivery simulation and legacy schema upgrade

PR #11 merged into `deployment/render-free` at `1d528eb`. The submitted revision `2a40417` also includes [PR #12 contacts and payment review](registration-contacts.md). This page preserves the earlier upgrade procedure and the reusable backup steps. **No deployment, schema change or backup is needed to read these docs.** Never run automated tests against production.

## Delivery design

PR #11 selectively adapted [PR #10](https://github.com/Kshitij-Panday/PartSaathi/pull/10/files) from `feature/delivery-tracking` at `cdb244c`, originally proposed against `main`. The source PR has 53 files, including 37 backend and 16 frontend files. Its rider pool, Nagpur locations, distance calculation, timeline and responsive layout are used here. The order screens embed the route. Do not merge the original PR on top of this implementation.

The source PR uses three new tables, scheduled position writes, manual creation and status changes, Leaflet tiles, OSRM and optional browser GPS. It enables demo OTP disclosure by default. This demo uses an offline SVG route and one durable timestamp instead. There is no OTP, delivery status write API, external booking, paid API, GPS permission or additional dependency. Buyer pickup and seller-managed transport are outside the simulated rider flow.

The existing transactional conditional claim sets `sos_requests.delivery_started_at` for stock-backed acceptance. Failed reservation rolls the claim back. The tracking endpoint also checks the selected match's reservation flag. Open orders, repairs and historical acceptances have no route. Existing SOS matching and reliability rules remain in effect, including asked-count updates for all pinged suppliers. A repair shop can be pinged even for synthetic parts.

GET `/api/deliveries/order/{id}` is available only to the owning buyer or the accepted supplier in their respective workspaces. The server derives progress from elapsed time. An assigned rider prepares for 12 seconds, travels for 40 seconds, arrives, then finishes at 56 seconds. A visible tracking panel refreshes approximately every two seconds until completion. Restarting the API or reopening an order recomputes the same trip from PostgreSQL. Travel distance uses synthetic endpoints and the Haversine formula. The accelerated countdown is demo time. Delivery completion is illustrative and never proves physical receipt.

## Upgrade after approval

For an independently approved change, follow steps 1–2 for backup. Check `information_schema.columns` before running any SQL file. Skip step 3 if the nullable timestamp already exists. Stop on any unexpected definition.

1. In Render check both services are still on `deployment/render-free`. Keep auto-deploy off during rollout. Record the previous successful deployment of each service. Keep the last known compatible revisions available. Check free build minutes and retain the [existing settings](render-deployment.md). No new environment variables are needed.
2. Back up the target Neon database before the change. Use the direct connection and verified TLS in a private PowerShell session with the existing secure libpq environment. Confirm the host, branch, database and role in Neon. Use a new private backup path outside the repo. Verify the archive and rehearse the restore in a separate empty database.

```powershell
$pg = 'C:\Program Files\PostgreSQL\18\bin'
$env:PGSSLMODE = 'verify-full'
$env:PGSSLROOTCERT = Join-Path $env:APPDATA 'postgresql\partsaathi-ca-bundle.pem'
$env:PGCHANNELBINDING = 'require'
$backup = Join-Path $env:LOCALAPPDATA ("PartSaathi-" + [guid]::NewGuid() + ".dump")
& "$pg\pg_dump.exe" -w -Fc --file=$backup
if ($LASTEXITCODE) { throw 'Backup failed. Stop.' }
& "$pg\pg_restore.exe" --list $backup | Out-Null
if ($LASTEXITCODE) { throw 'Archive unreadable. Stop.' }
Get-FileHash -Algorithm SHA256 $backup
```

3. Only for a legacy schema missing `delivery_started_at`, after confirming the backup and target, run [the additive SQL migration](sql/pre-submission.sql) once in the Neon SQL editor on the intended production branch and database. Alternatively, from the reviewed checkout and verified shell use the following commands.

```powershell
& "$pg\psql.exe" -X -w -v ON_ERROR_STOP=1 -f docs/sql/pre-submission.sql
if ($LASTEXITCODE) { throw 'Stop before deployment. Check locks and permissions.' }
& "$pg\psql.exe" -X -w -c "SELECT data_type,is_nullable FROM information_schema.columns WHERE table_schema='public' AND table_name='sos_requests' AND column_name='delivery_started_at'"
```

Expect one nullable timestamp with time zone. The SQL has a five-second lock timeout. No backfill, role edits, seeding or schema recreation is required. The previous API tolerates the new column. The updated Render profile validates the schema and will fail if that column is missing.

4. Before starting the submitted API, also verify the [contact schema](registration-contacts.md#upgrading-an-existing-database). Apply only missing changes under a separately approved release plan. Never rerun a migration just because the application restarted.
5. For an authorized release follow the [Render runbook](render-deployment.md). Deploy the API, verify readiness and authentication, then release the matching frontend. Check workspace switching, history and search. Do not accept old demonstration quotes during verification.
6. For rollback use the last known compatible site and API revisions recorded in step 1. Keep the additive columns and database intact. `911f8f0` predates switching and tracking. It was the original PR #11 rollback baseline.

## Recording

For a fully isolated recording use a disposable database or the memory profile and two separate browser profiles. One account can do both jobs, but a purchase requires two different parties. Sign in ahead of time. Switch one account to Supplier, add a unique item with two units and a price. In the other account use Buyer, search the exact part, raise the SOS, then open the supplier inbox and quote. Accept on the buyer side. Keep the active order in view for the minute-long simulation. Reopen from history or the winning supplier's inbox. Verify one unit remains. The simulation starts immediately at acceptance.

For technician provisioning and the account browser regression see [accounts](astra/accounts.md). Use [the disposable database checks](setup.md#5-checks) for PostgreSQL coverage, including contact uniqueness and delivery rollback. Run `node --test frontend/tests/*.test.js` for frontend unit tests.

## Messaging

[WhatsApp W2](whatsapp.md) uses the signed webhook, verified supplier bindings, provider status callbacks, deduplicated replies and the existing OfferService. No real provider test is part of this upgrade. In-app inbox updates are separate from Meta messaging. Verified phone mappings still require a stored supplier role and a matching account ID and username. Switching workspaces never registers a phone. Keep Meta credentials unset for the demonstration.
