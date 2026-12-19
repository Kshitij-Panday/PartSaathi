# Authenticated browser regression

Use [local setup](../../../docs/setup.md) with Java 21, Maven, Node.js, Edge or Chromium and Playwright Core. Run from the repository root. The current end-to-end entry point is [accounts.cjs](accounts.cjs). It creates synthetic accounts, an inventory batch and SOS records. Keep it on an isolated instance.

## Windows rehearsal with volatile storage

Use free loopback ports 5183 and 18441. In terminal A, in a fresh PowerShell session, build and launch the API. The random invitation stays in this shell and is inherited by the local API and test process. Return to terminal A for the test after terminal B is serving the site.

```powershell
mvn.cmd -f backend/pom.xml -DskipTests package
if ($LASTEXITCODE) { throw 'Package failed' }
$env:DEMO_ORIGIN = 'http://127.0.0.1:5183'
$env:DEMO_API = 'http://127.0.0.1:18441'
$env:FRONTEND_URL = $env:DEMO_ORIGIN
$env:TECHNICIAN_INVITE = [guid]::NewGuid().ToString('N')
$env:RUN_HYBRID = 'false'
$env:CHROMIUM_PATH = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
$tools = Join-Path $env:TEMP ('partsaathi-browser-' + [guid]::NewGuid())
npm.cmd install --prefix $tools --no-save --ignore-scripts playwright-core@1.66.0
$env:NODE_PATH = Join-Path $tools 'node_modules'
$server = Start-Process java -WindowStyle Hidden -PassThru -ArgumentList @(
    '-jar','backend/target/app.jar','--spring.profiles.active=memory',
    '--server.address=127.0.0.1','--server.port=18441',
    '--whatsapp.enabled=false','--hybrid.enabled=false'
)
```

In terminal B, start the independent frontend preview. Keep this terminal open.

```powershell
npm.cmd --prefix frontend ci
$env:VITE_API = 'http://127.0.0.1:18441'
$env:VITE_APP_MODE = 'development'
npm.cmd --prefix frontend run build
if ($LASTEXITCODE) { throw 'Build failed' }
Set-Location frontend
node node_modules/vite/bin/vite.js preview --host 127.0.0.1 --port 5183 --strictPort
```

Back in A, confirm an unauthenticated request returns 401, then run the test.

```powershell
curl.exe -s -o NUL -w "%{http_code}" "$env:DEMO_API/auth/me"
node frontend/tests/browser/accounts.cjs
```

Check the exit code and the assertions for account creation, CSV import, technician assignment and revocation, quote acceptance, refresh, double-click protection, delivery, stock, mobile layout and re-login. Allow a minute for delivery. When finished use `Stop-Process -InputObject $server` in A to stop only the process you launched. Close A to discard test variables and press Ctrl+C in B.

## Other suites

- [Register OCR](../../../docs/paper-register.md#regression-checks) uses `registerMetrics.cjs` or `register.cjs`. The latter requires a fresh test database.
- [WhatsApp](../../../docs/whatsapp.md) uses a simulated provider. [Hybrid search](../../../docs/hybrid-search.md#verification) adds local model checks.
- `run.cjs stage2` through `stage4` are historical fixtures from earlier UI stages. They assume older navigation or unauthenticated access. Use the account workflow above for the submitted UI. Never publish a browser-test build pointing at loopback.
