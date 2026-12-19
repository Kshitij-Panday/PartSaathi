# PartSaathi on Render Free and Neon Free

## Submitted environment

[Public frontend](https://partsaathi.onrender.com) · [API readiness](https://partsaathi-api.onrender.com/healthz) · [Design](architecture.md)

The submitted baseline is `deployment/render-free` at `2a40417`. Its frontend uses `VITE_API=https://partsaathi-api.onrender.com` and its API allows `FRONTEND_URL=https://partsaathi.onrender.com`. Keep AI ranking and WhatsApp off. The dashboard steps below describe provisioning a separate environment. **Do not bootstrap, migrate or redeploy the existing submission for documentation edits.**

For an approved future upgrade, record the last compatible API and frontend revisions, back up and rehearse a restore, verify the schema, and apply only missing approved SQL. Deploy the backend first. Verify readiness and authenticated reads before releasing the frontend from the same revision. Retain additive columns on application rollback.

## Provisioning overview

Use one Render Static Site, one Docker Free Web Service and one external Neon Free database. Use the GitHub repo `Kshitij-Panday/PartSaathi` and branch `deployment/render-free` for both Render services. Use the dashboard so you can confirm the free choices, bootstrap the database and copy the actual assigned origins. No Blueprint, Render database, disk, worker, cron job or AI endpoint is needed.

**New independent environment only** — Use option A below, then deploy the API, deploy the site, and set the API's allowed origin to the final site URL. Only use synthetic accounts and stock for a public demo. Registration is available to visitors. Do not use the demo for real customer data.

For an existing deployment at `1d528eb`, follow the [registration contact upgrade](registration-contacts.md) before starting the updated API. Older databases at `911f8f0` also need the [pre-submission upgrade](pre-submission.md) first. Check schema state after restoring any backup and apply only missing migrations.

## 1. Check costs and create the database

- Choose a free Render workspace without a payment method. Keep auto-deploy off and use standard builds. Check the dashboard for remaining shared build minutes and bandwidth before deploying. Overage can be billable with a payment method. Stop if asked for a paid plan or add-on. [Render Free limits](https://render.com/docs/free) include 750 web-service hours per workspace per month, shared across free services.
- In Neon, choose **New project → Free**, PostgreSQL **18**, and a region close to the Render API. Leave scale-to-zero enabled. Check the current [Neon Free allowances](https://neon.com/pricing) against your database size, compute and transfer usage before importing. Do not upgrade if the data won't fit. Use option A instead.
- Create a dedicated empty database such as `partsaathi_demo`. In **Connect**, select the correct branch, database and owner role. Switch connection pooling **off**. Use the direct hostname for both restore and the API, with port `5432`. Copy the host, database and role separately. Keep passwords in a secret store.
- There is no Flyway or Liquibase history. Hibernate manages the inventory, SOS, offer, matching and WhatsApp schema. Three additional tables are created by `AccountStore`. The Render profile validates the mapped schema, checks JDBC columns, disables SQL initialization and skips demo seeding and inventory backfills. It will fail on an empty schema. Prepare the database **once** using exactly one option below.

### Windows preflight for both options

Use a fresh PowerShell process in `D:\PartSaathi` with Java 21, Maven and PostgreSQL 18 client tools. Supply `NEON_HOST`, `NEON_DATABASE`, `NEON_USER` and `NEON_PASSWORD` through secure process environment injection. Never paste passwords into the commands. For libpq, set `PGSSLROOTCERT` to a trusted public CA bundle path if the client lacks system roots. Keep certificate and hostname verification enabled. See [PostgreSQL TLS](https://www.postgresql.org/docs/18/libpq-ssl.html).

```powershell
$ErrorActionPreference = 'Stop'
$pg = 'C:\Program Files\PostgreSQL\18\bin'
function Confirm-PgSuccess {
    if ($LASTEXITCODE -ne 0) { throw "Database command failed. Stop and inspect the error." }
}
function Select-NeonDemo {
    if ($env:NEON_HOST -notmatch '^[a-z0-9.-]+\.neon\.tech$' -or
        $env:NEON_HOST -match '-pooler\.' -or $env:NEON_DATABASE -notmatch '^[a-zA-Z0-9_-]+$' -or
        !$env:NEON_USER -or !$env:NEON_PASSWORD) { throw 'Check the direct Neon endpoint and credentials' }
    $env:PGHOST = $env:NEON_HOST
    $env:PGPORT = '5432'
    $env:PGDATABASE = $env:NEON_DATABASE
    $env:PGUSER = $env:NEON_USER
    $env:PGPASSWORD = $env:NEON_PASSWORD
    $env:PGSSLMODE = 'verify-full'
    if (!$env:PGSSLROOTCERT) { $env:PGSSLROOTCERT = 'system' }
    & "$pg\psql.exe" -X -w -v ON_ERROR_STOP=1 -c '\conninfo' -c 'SELECT current_database(), current_user, version()'
    Confirm-PgSuccess
    $tables = & "$pg\psql.exe" -X -w -Atc "SELECT count(*) FROM pg_tables WHERE schemaname NOT IN ('pg_catalog','information_schema')"
    Confirm-PgSuccess
    if ($tables -ne '0') { throw 'Choose a new, empty Neon database' }
}
Select-NeonDemo
```

Verify the reported database, role, PostgreSQL major version and TLS connection information. Review the selected endpoint in Neon. Stop on any mismatch.

### Option A — Start with fresh synthetic stock (recommended)

Run the existing local initialization once, targeting only the verified **empty Neon demo database**. The default profile can write schema and seed rows. Keep it off Render. Run this block in the same shell after the preflight. This JDBC query string applies only to this one-time local bootstrap.

```powershell
mvn.cmd -f backend/pom.xml -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'Maven package failed' }
Select-NeonDemo
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://$($env:NEON_HOST):5432/$($env:NEON_DATABASE)?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory"
$env:SPRING_DATASOURCE_USERNAME = $env:NEON_USER
$env:SPRING_DATASOURCE_PASSWORD = $env:NEON_PASSWORD
$env:SPRING_PROFILES_ACTIVE = 'default'
$env:SPRING_JPA_DDL_AUTO = 'update'
$env:WHATSAPP_ENABLED = 'false'
$env:HYBRID_SEARCH_ENABLED = 'false'
java -jar backend/target/app.jar --server.address=127.0.0.1 --server.port=18452
```

Wait until startup finishes and the stock counts in section 2 are visible in the Neon SQL Editor. Stop this temporary process with Ctrl+C and close the shell. Never run Maven integration tests against Neon.

### Option B — Preserve an approved local demo dataset

Only transfer a dataset reviewed for public use. A full dump includes password hashes, roles, phone mappings, messages and request history. If the source contains sensitive data, use option A or prepare a reviewed synthetic export in an isolated clone. Never sanitize the original in place.

1. Arrange a quiet window without writes. Use the preflight shell with `LOCAL_PG_PASSWORD` supplied securely for the existing local role. The source below is the Windows PostgreSQL instance. Confirm the identity and version in the output before continuing. Use matching major-version clients and a matching Neon server. Never restore a newer server's dump into an older server. Check required extensions are available on Neon.
2. Create an independent backup first in a private, encrypted, non-synced directory outside Git. Keep it safe and test restore into a separate empty scratch database before making the transfer archive. [PostgreSQL dump](https://www.postgresql.org/docs/18/app-pgdump.html) and [Neon migration](https://neon.com/docs/import/migrate-from-postgres) describe the archive format and permissions.

```powershell
if (!$env:LOCAL_PG_PASSWORD) { throw 'Local database credentials missing' }
$env:PGHOST = 'localhost'
$env:PGPORT = '5432'
$env:PGDATABASE = 'partsaathi'
$env:PGUSER = 'partsaathi_user'
$env:PGPASSWORD = $env:LOCAL_PG_PASSWORD
$env:PGSSLMODE = 'prefer'
if ($env:PGSSLROOTCERT -eq 'system') { $env:PGSSLROOTCERT = $null }
& "$pg\pg_dump.exe" --version
& "$pg\pg_restore.exe" --version
& "$pg\psql.exe" -X -w -v ON_ERROR_STOP=1 -c 'SELECT current_database(), current_user, version(), pg_size_pretty(pg_database_size(current_database()))' -c 'SELECT extname FROM pg_extension'
Confirm-PgSuccess
```

```powershell
$folder = Join-Path $env:LOCALAPPDATA ("PartSaathiBackups\" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $folder | Out-Null
$backup = Join-Path $folder 'local-backup.dump'
& "$pg\pg_dump.exe" -w -Fc --file=$backup
Confirm-PgSuccess
& "$pg\pg_restore.exe" --list $backup | Out-File (Join-Path $folder 'backup-list.txt')
Confirm-PgSuccess
Get-FileHash -Algorithm SHA256 $backup
```

Check the contents list. To rehearse the backup, use the restore flags below with `$backup` and a **different empty scratch database**. Compare counts with the source. Keep the original shell pointed at the local source until the separate export finishes.

```powershell
if ($env:PGHOST -ne 'localhost' -or $env:PGDATABASE -ne 'partsaathi') { throw 'Wrong source' }
$transfer = Join-Path $folder 'demo-transfer.dump'
& "$pg\pg_dump.exe" -w -Fc --no-owner --no-acl --file=$transfer
Confirm-PgSuccess
& "$pg\pg_restore.exe" --list $transfer | Out-File (Join-Path $folder 'transfer-list.txt')
Confirm-PgSuccess
Get-FileHash -Algorithm SHA256 $transfer
```

3. Recheck the reviewed data and target, then restore in one transaction. Omit source ownership and grants. Never run `--clean`, `--create`, `DROP`, `TRUNCATE` or a restore against the local source. A failed restore needs investigation before retrying in an empty target. See [pg_restore](https://www.postgresql.org/docs/18/app-pgrestore.html).

```powershell
Select-NeonDemo
& "$pg\pg_restore.exe" -w --dbname=$env:NEON_DATABASE --no-owner --no-acl --single-transaction --exit-on-error $transfer
Confirm-PgSuccess
```

Close the temporary shell after verification. Keep the backup private and retain the original database unchanged.

## 2. Verify the schema before exposing the API

In the Neon SQL Editor select the correct database and branch, then run read-only checks. For a migration, compare all public table counts and representative part numbers with the source during the quiet window. Verify account and request relationships without printing private fields.

```sql
SELECT count(*) AS public_tables FROM pg_tables WHERE schemaname = 'public';
SELECT (SELECT count(*) FROM sellers) AS sellers,
       (SELECT count(*) FROM inventory_items) AS inventory,
       (SELECT count(*) FROM part_compatibilities) AS compatibility,
       (SELECT count(*) FROM auth_accounts) AS accounts,
       (SELECT count(*) FROM auth_assignments) AS assignments,
       (SELECT count(*) FROM auth_reviews) AS reviews;
```

Verify `public.sos_requests.delivery_started_at` is nullable `timestamp with time zone`. Verify nullable email and mobile columns and unique constraints using [the contact checks](registration-contacts.md#upgrading-an-existing-database). Table totals alone cannot detect these differences.

A fresh PR #9 schema had 14 public tables, 5 sellers, 5 inventory rows, 2 compatibility rows and no accounts. A restored database should match its own source. Use a dedicated runtime role with schema usage, table read/write and sequence usage privileges where available. Keep schema ownership for migration work. If validation fails, check the database selection, permissions and schema version. Prepare a corrected copy offline. Do not enable schema updates on a live service.

## 3. Create the API on Render

In **New → Web Service**, connect GitHub and grant access to this repository only. Choose the repository and configure [Docker on Render](https://render.com/docs/docker).

| Dashboard field | Value |
| --- | --- |
| Name / region | An available API name / near the Neon project |
| Branch / auto-deploy | `deployment/render-free` / Off |
| Runtime / instance | Docker / **Free** (one instance) |
| Root Directory | `backend` |
| Dockerfile Path / Docker Build Context | `./Dockerfile` / `.` relative to the [root directory](https://render.com/docs/monorepo-support) |
| Docker Command / pre-deploy command | Leave both blank |
| Health Check Path | `/healthz` |
| Persistent disk / extra services | None |

Set these under **Environment** before the first deploy. Use the actual assigned frontend origin if known. Otherwise start with the reserved example `https://frontend.invalid` and replace it in step 4. Do not trust an unclaimed site name.

| API variable | Value |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `render` only. Required for TLS settings, schema validation, health and cross-site cookies |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<direct-neon-host>:5432/<database>` with the placeholders replaced, no query, password or username |
| `SPRING_DATASOURCE_USERNAME` | Neon runtime role |
| `SPRING_DATASOURCE_PASSWORD` | That role's password, entered only as a backend secret |
| `FRONTEND_URL` | Single exact HTTPS site origin, no slash, path, wildcard or list |
| `WHATSAPP_ENABLED` | `false`. Leave all WhatsApp credentials unset |
| `HYBRID_SEARCH_ENABLED` | `false`. Leave the AI endpoint unset |
| `TECHNICIAN_INVITE` | Optional private random value of at least 24 characters for separate technician invitation redemption. Leave unset to disable redemption |

Do not set schema overrides, `JAVA_TOOL_OPTIONS` or `PORT`. The container uses Render's assigned `PORT` on `0.0.0.0` and falls back to `8080` locally. The profile sets [pgJDBC](https://jdbc.postgresql.org/documentation/ssl/) `sslmode=verify-full` with JVM trust roots and rejects URL options that could override it. Use the direct Neon hostname and keep credentials in separate environment variables. Hikari permits three connections and can idle down to zero.

Choose **Create Web Service**. Confirm that the logs show the `render` profile, disabled WhatsApp and successful startup. Copy the assigned HTTPS API origin. Check [readiness](https://render.com/docs/health-checks) at `https://<api-host>/healthz`. The endpoint returns 200 when Spring is accepting requests and 503 while unready. It opens no session and does no SQL, so routine probes do not keep Neon awake. Test login and search separately.

## 4. Create the frontend and finish CORS

Choose **New → Static Site** in Render with the same repo. Use [Static Site](https://render.com/docs/static-sites) settings below.

| Field | Value |
| --- | --- |
| Branch / auto-deploy | `deployment/render-free` / Off |
| Root Directory | `frontend` |
| Build Command | `npm ci && npm run build -- --mode render` |
| Publish Directory | `dist` |
| `SKIP_INSTALL_DEPS` | `true` so the build command installs dependencies once from the lockfile |
| `VITE_API` | The assigned API origin, e.g. `https://<api-host>`, no path |
| `VITE_APP_MODE` | `judge` |
| `NODE_VERSION` | `24.24.0` ([Render Node version](https://render.com/docs/node-version)) |

Only public values belong in Vite variables. The Render build rejects missing, HTTP and localhost API origins. After changing `VITE_API`, rebuild the Static Site. URLs use a hash such as `/#inventory-search`, so refresh requests `/` and needs no route rewrite.

Choose **Create Static Site**. Copy the actual HTTPS origin, including any Render suffix. In the API's **Environment**, set `FRONTEND_URL` to that exact origin and save with redeploy. Wait for readiness again. Verify both services use the same Git revision.

The browser sends credentials and `X-PartSaathi` on API requests. Spring accepts credentialed CORS from one frontend. Separate `onrender.com` hosts are cross-site under the [public suffix list](https://publicsuffix.org/list/public_suffix_list.dat). The API cookie is host-only, `Secure`, `HttpOnly`, `SameSite=None`, `Path=/` and [partitioned](https://developer.mozilla.org/en-US/docs/Web/Privacy/Guides/Third-party_cookies/Partitioned_cookies). Use a current Edge or Chrome for the demo. Some privacy policies can still reject cookies. Stay on the same top-level site and sign in there. Sessions live in memory, expire after 30 minutes idle and can disappear on sleep, restart or redeploy. Database records persist separately.

## 5. Verify an authorized release

Replace both placeholders. The preflight should return the exact site origin and `Access-Control-Allow-Credentials: true`. A different origin should return 403.

```powershell
$api = 'https://<api-host>'
$site = 'https://<site-host>'
curl.exe -i "$api/healthz"
curl.exe -i -X OPTIONS "$api/auth/login" -H "Origin: $site" -H 'Access-Control-Request-Method: POST' -H 'Access-Control-Request-Headers: content-type,x-partsaathi,x-account,x-workspace'
curl.exe -i -X OPTIONS "$api/auth/login" -H 'Origin: https://other.invalid' -H 'Access-Control-Request-Method: POST'
```

1. Visit the static site. Sign in with an authorized demo account. Use fresh synthetic registration only in an isolated environment. Reload the search tab, check `/auth/me` succeeds, then sign out and back in. A 401 after refresh warrants checking cookie attributes, browser restrictions and both exact origins. Never use wildcard CORS.
2. With the fresh seed, `6205-2RS` should find exact stock, `6205-ZZ` alternatives remain subject to approval, `6206-2RS` should exclude `6205` stock, and `bearing for industrial machinery` should find inventory. Verify `semanticStatus=DISABLED` in the search response. Check counts again after a redeploy.
3. Rehearse OCR with a synthetic label. Browser-side PaddleOCR/OpenCV loads large JavaScript and WASM assets and may fetch models from `paddle-model-ecology.bj.bcebos.com` and `cdn.jsdelivr.net`. Test on the presentation network and allow time for downloads. Keep typed search available.
4. Check Render and Neon usage. Render [Free](https://render.com/docs/free) can sleep after 15 idle minutes. Open the API health URL a couple of minutes before presenting, then sign in and run a real search to wake Neon. Avoid background pings and repeated builds. For rollback redeploy the last known compatible revision of both services. Retain the database and backups. If a restore is needed, restore into a new empty database and verify it before switching the API.

## Sizing and AI decision

The [Free instance](https://render.com/docs/compute-plans) provides 0.1 CPU and 512 MB. The Java 21 container caps heap at 192 MiB, uses Serial GC and one JVM processor, bounds direct memory, metaspace, code cache and stacks, and limits Tomcat to 16 request threads. In a local Docker run with 512 MiB memory, no extra swap, 0.1 CPU and a separate PostgreSQL 18 TLS server, the final image reached readiness in about 76 seconds. Memory peaked at roughly 253 MiB through readiness and 261 MiB during the browser smoke test. An earlier run peaked at 296 MiB. These measurements cover a small demo. Sustained concurrency, large imports and live hosting latency remain untested.

Keep MiniLM local. The [existing benchmark](hybrid-search.md) measured 479.6 MiB RSS after concurrent requests and 185 seconds for first initialization with cached files. That leaves only about 32 MiB before a 512 MiB limit, without a measured peak. Weights alone are about 87 MiB. An ephemeral cache can require another download, and concurrent inference adds buffers and CPU contention. The service and Java client expect loopback. A separate free web service cannot receive Render private network traffic and would share the workspace hours. Do not expose FastAPI or bundle it with Java. Deterministic retrieval, compatibility filtering and technician checks remain available. Reconsider public AI only after a security review and separate cold-start, peak-memory and concurrent inference measurements.
