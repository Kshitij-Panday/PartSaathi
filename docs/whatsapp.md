# WhatsApp SOS notifications and replies

**Submitted demo** — Live Meta delivery is disabled. The video shows example messages. Supplier notifications and inbound replies are implemented. Buyer quote updates are available in the app. Registration contacts never enroll a recipient.

WhatsApp is optional. Leave `WHATSAPP_ENABLED=false` for normal development. The authenticated Supplier Inbox and Buyer History work independently. No frontend secrets or new browser routes are needed.

## Verify a supplier before activation

1. Have the supplier sign in to their existing account. Check the canonical username, stored supplier role and seller ID using authenticated `GET /auth/me` **without** an `X-Workspace` override. The selected Supplier tab alone cannot establish the stored role. Never request their credentials or session cookie.
2. Verify control of the intended WhatsApp number outside PartSaathi. Have the authenticated supplier send a fresh one-time challenge from that number to an operator-controlled test conversation. Check the sender and challenge, obtain consent for SOS templates and record the approval securely. The application does not perform an automated ownership challenge.
3. Supply `WHATSAPP_VERIFIED_SUPPLIERS` as a backend secret containing comma-separated `<sellerId>:<username>:<internationalDigits>` entries. Use 10–15 digits including country code, with no plus or spaces. Each ID, username and phone must be unique. Only provision existing accounts. An invalid entry disables the whole list. The server checks account ID and role at startup and again on use.
4. Restart to load changes. Remove revoked bindings immediately and restart all replicas. Before reassigning a phone or changing an account binding, disable messaging and let outstanding references expire. Never place the list in Git or a VITE variable.

## Test setup with Meta

Use an isolated database and only authorized test recipients. Follow the [Meta Cloud API setup guide](https://developers.facebook.com/documentation/business-messaging/whatsapp/get-started) for the current developer console.

1. Configure WhatsApp on a Meta developer app. Select its test sender and authorize the test recipient. Record the sender's phone number ID and WhatsApp Business Account ID. The displayed telephone number is different from the phone number ID.
2. Prepare an approved template with two text body parameters in order, the public SOS reference and the part description. Include instructions to reply with `YES <reference> <price>` or `NO <reference>`. A direct reply quoting the template can use `YES 450.50` or `NO`. A bare YES never creates a quote.
3. Set server environment variables `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_BUSINESS_ACCOUNT_ID`, `WHATSAPP_ACCESS_TOKEN`, `WHATSAPP_APP_SECRET`, a distinct random `WHATSAPP_VERIFY_TOKEN`, `WHATSAPP_NOTIFICATION_TEMPLATE`, `WHATSAPP_TEMPLATE_LANGUAGE` and `WHATSAPP_API_VERSION` matching the configured app and template. Confirm a supported Graph API version before use. Keep the verified list empty during webhook setup.
4. Only with authorization, enable `WHATSAPP_ENABLED=true` in the isolated backend. Expose `/webhooks/whatsapp` over HTTPS, preserving the exact POST bytes and signature header. Suppress request bodies, tokens and query strings from access logs. Configure the callback and verify token, then subscribe to the messages field for the correct account. GET returns the challenge for a matching subscribe request. POST verifies HMAC-SHA256, the destination phone ID and the configured business ID before processing any entry. See [Meta's message examples](https://developers.facebook.com/docs/whatsapp/guides/interactive-messages?locale=en_US).
5. Add only verified test bindings. Create a new matching SOS, verify receipt on the test phone, reply, inspect both account feeds and confirm the buyer can accept exactly once. Check provider delivery callbacks separately. HTTP acceptance alone does not demonstrate handset delivery.
6. Before production, obtain explicit approval, use a registered sender, scoped and rotated production credentials, approved template and verified opt-ins. Check schema, HTTPS, logging, monitoring, callback delivery and rollback on staging first. Disable messaging and restart to stop dispatch and webhook processing. Existing in-app records remain available.

## Persistence and failure handling

The existing Hibernate update configuration adds nullable unique `sos_requests.public_ref`, `whatsapp_notifications` and `whatsapp_inbound_messages`. Review DDL before deploying to a managed database. No historical backfill is needed. Requests created without dispatch configuration or verified contacts have no reference. Do not backfill old requests to trigger sends.

The scheduler uses MatchingService (three eligible sellers per 30 seconds) and polls every 5 seconds by default. Configuration keys are `whatsapp.wave-poll-ms` and `whatsapp.request-window`. The default 24-hour window is an application cutoff for **both sends and replies**, independent of the in-app SOS lifetime. Override with `WHATSAPP_REQUESTWINDOW` using Spring duration syntax, for example `2h`.

A database constraint permits one notification per request and seller across wave reordering. Explicit failures without a provider ID can retry up to three attempts total. Timeouts, network errors, HTTP 5xx and missing acceptance IDs are uncertain. Inspect uncertain or stuck pending rows against provider records manually before intervening. There is no automatic replay of those rows. Signed replies require a matching sent, delivered or read notification, an open request, an unlocked assignment and current eligibility. The claim, OfferService write and processed status share a PostgreSQL transaction. Repeated provider IDs do not change the offer. A supplier may revise a quote with a new message while still eligible.

## Local regression with no external delivery

Use a fresh PostgreSQL database on loopback named `wa_test_<lowercaseRunId>`. Set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` through the test environment. Use the default local Spring configuration, no external config overrides, and no real credentials. Run from the project root with Java 21 and frontend dependencies installed.

```powershell
$env:WHATSAPP_ENABLED = 'false'
$env:RUN_POSTGRES_TESTS = 'true'
mvn -f backend/pom.xml "-Dtest=*Test,PostgresImportRollbackIT" "-Dverify.pg.rollback=true" clean package
$env:VITE_API = 'http://127.0.0.1:18441'
$env:TEST_DIST = Join-Path $env:TEMP ("wa-ui-" + [guid]::NewGuid())
npm.cmd --prefix frontend run build -- --outDir "$env:TEST_DIST"
node --test frontend/tests/ocrPhase4.test.js
$env:SPRING_JAR = (Resolve-Path backend/target/app.jar).Path
$env:TECHNICIAN_INVITE = [guid]::NewGuid().ToString('N')
$env:RUN_ACCOUNT_REGRESSION = 'true'
node frontend/tests/browser/whatsapp.cjs
```

Set `NODE_PATH` to a directory containing playwright-core and `CHROMIUM_PATH` to an installed Chromium browser as described in the [browser test guide](../frontend/tests/browser/README.md). Reserve ports 18440 and 18441. The harness starts its own Java processes and local HTTP provider, creates unique test accounts and restarts the backend to verify replay protection. It leaves test records in the disposable database. Use a clean database for each browser run.
