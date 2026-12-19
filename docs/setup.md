# Run the submitted application locally

Use Windows PowerShell from the repository root. Java 21, Maven 3.9 and Node.js 24 with npm are sufficient for the memory demo. PostgreSQL, Docker, Python and Meta credentials are optional. [Release overview](../README.md) · [Deployment](render-deployment.md)

## 1. Check the checkout and ports

For a new checkout, use `git clone --branch deployment/render-free https://github.com/Kshitij-Panday/PartSaathi.git`. In an existing checkout, keep local work intact. The submission baseline is `2a40417`. Use a separate worktree to reproduce it if needed.

```powershell
git status -sb
git log -1 --oneline
java -version
mvn.cmd -version
node --version
npm.cmd --version
Get-NetTCPConnection -State Listen -LocalPort 8080,5173 -ErrorAction SilentlyContinue
```

Check any existing listeners before launching services. Use clean shells without production variables. Never point development or tests at the submitted Neon database. The commands below assume free ports.

## 2. Start the API in a disposable memory profile

```powershell
$env:SPRING_PROFILES_ACTIVE = 'memory'
$env:FRONTEND_URL = 'http://localhost:5173'
$env:PORT = '8080'
$env:WHATSAPP_ENABLED = 'false'
$env:HYBRID_SEARCH_ENABLED = 'false'
mvn.cmd -f backend/pom.xml spring-boot:run
```

This profile excludes JDBC and JPA auto-configuration. Accounts, inventory changes and requests disappear on restart. Stop with Ctrl+C. An unauthenticated `GET http://localhost:8080/auth/me` should return 401. The `/healthz` endpoint exists only in the Render profile.

## 3. Start React in a second terminal

```powershell
$env:VITE_API = 'http://localhost:8080'
$env:VITE_APP_MODE = 'development'
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev -- --host localhost --port 5173 --strictPort
```

Open [localhost:5173](http://localhost:5173). Keep both hosts as `localhost`. Mixing it with `127.0.0.1` can break cookies and exact-origin checks. Frontend values can also go in ignored `frontend/.env.local`. Restart Vite after a change. Everything prefixed `VITE_` is public.

Follow the [two-account rehearsal](../README.md#try-the-workflow). For approval testing, provision an isolated technician using the [account guide](astra/accounts.md). Optional [MiniLM setup](../ai-service/README.md) runs on loopback. Leave WhatsApp off for local demos.

## 4. Optional persistent local storage

Use a fresh terminal and a **dedicated empty local** database. The default Spring profile can create or update tables, seed demo data and backfill inventory. A shared database requires separate migration planning.

| Option | Host port | Configuration |
|---|---|---|
| Local PostgreSQL 18 | Usually 5432 | Supply a dedicated database name, role and password. The examples below use a scratch database named `partsaathi_demo`. |
| Repository [Compose service](../docker-compose.yml) | 5433 with the root example, otherwise 5432 by default | PostgreSQL 16 Alpine. For a new local volume copy [.env.example](../.env.example) to an unused ignored `.env`, replace placeholders locally and run `docker compose up -d postgres`. Check `docker compose ps`. |

Compose reads the root `.env`. A Maven process in PowerShell does not automatically import it. Set the three Spring variables in the API process. Use the actual port and database. The Compose example uses database and role `partsaathi`. Updating a Compose environment file does not reset credentials on an existing volume. Use `docker compose stop postgres` to stop a demo container without deleting data.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'default'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/partsaathi_demo'
$env:SPRING_DATASOURCE_USERNAME = Read-Host 'Local demo database role'
$secret = Read-Host 'Local demo database password' -AsSecureString
try {
    $env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    $env:SPRING_JPA_DDL_AUTO = 'update'
    $env:FRONTEND_URL = 'http://localhost:5173'
    $env:WHATSAPP_ENABLED = 'false'
    $env:HYBRID_SEARCH_ENABLED = 'false'
    mvn.cmd -f backend/pom.xml spring-boot:run
} finally {
    Remove-Item Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
    $secret.Dispose()
}
```

Use the frontend from step 3. Reopen the app after a backend restart and sign back in to verify persistence. Render uses schema validation and separate credentials. Never use the local bootstrap command there.

## 5. Checks

In a clean shell without database or integration-test overrides, from the repository root.

```powershell
mvn.cmd -f backend/pom.xml clean package
npm.cmd --prefix frontend ci
node --test frontend/tests/*.test.js
$env:VITE_API = 'http://localhost:8080'
npm.cmd --prefix frontend run build
```

Build outputs are `backend/target/app.jar` and `frontend/dist`. A local build targets the local API. Use the [Render build settings](render-deployment.md) for a separate deployment. Report skipped tests separately. The default suite alone does not establish PostgreSQL coverage.

For full database coverage, use a separate, freshly created loopback PostgreSQL database. Verify the server and database name before running any tests. In a dedicated shell set the three datasource variables for that disposable target, use the default profile and leave external integrations off. Some tests commit real rows. These flags must stay out of normal development and deployment settings.

```powershell
$env:RUN_POSTGRES_TESTS = 'true'
$env:RUN_DISPOSABLE_DELIVERY_TESTS = 'true'
$env:RUN_DISPOSABLE_CONTACT_TESTS = 'true'
mvn.cmd -f backend/pom.xml "-Dtest=*Test,PostgresImportRollbackIT" "-Dverify.pg.rollback=true" clean package
```

Close the dedicated shell afterwards. Other checks have their own setup.

- [Account browser checks](../frontend/tests/browser/README.md) cover registration, role isolation and transactions.
- [PostgreSQL and delivery tests](pre-submission.md#recording) require an isolated database. Never enable destructive test flags for a shared instance.
- [Register OCR checks](paper-register.md#regression-checks) and [search evaluation](hybrid-search.md#verification) have separate prerequisites.
