# PartSaathi accounts

Authentication code lives in `backend/src/main/java/sos/auth` and `frontend/src/auth`. The app and API client use one cookie session. The browser interceptor covers Sessions, Access and the inventory, import, SOS, alternative and delivery controllers. Register new protected controllers explicitly and test their authorization. Keep future provider webhooks on separate provider authentication.

## Try the workflow

Registration accepts optional email and mobile details. Existing PostgreSQL databases require the [contact migration](../registration-contacts.md) before starting the new backend. Memory mode and fresh development schemas need no manual migration.

Start the backend with Java 21 and Maven using `mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=memory`. Run `npm ci` and `npm run dev` from frontend. Use http://localhost:5173 with the backend at http://localhost:8080. Use the same hostname for both. Memory data disappears on restart. For PostgreSQL use a disposable database and the standard Spring datasource settings with the default profile. Startup creates auth_accounts, auth_assignments and auth_reviews. Each ordinary account gets one seller ID for both workspaces. No existing identity is linked or overwritten.

1. Use separate browser profiles for different parties. Create a normal account, select Supplier, add a distinctive part such as PUMP-AB with quantity 3, and leave that profile open.
2. Register a buyer, search for PUMP-AB and raise an SOS. Open Supplier inbox as the supplier, choose Reply for PUMP-AB and send a quote. In the buyer profile, open Request history and select the request to accept the quote. Check the supplier and actual quoted amount on the demo payment screen, then choose **Confirm and Continue to Delivery**. Refresh supplier inventory to see quantity 2.
3. For substitute review, set TECHNICIAN_INVITE to a random secret of at least 24 characters before starting the backend. With no key, technician registration is disabled. Provision the technician using an authorized client via POST /auth/technician-invitations/redeem with username, password and invitation in the JSON body, plus the X-PartSaathi header. Keep the secret out of URLs, logs and client builds. The normal registration endpoint rejects technician creation even with an invitation. Sign in using the standard login page. Raise a buyer SOS for 6205-2RS. Enter the technician username in Substitute review and assign. The technician enters that SOS number in Part & Alternative Search and reviews the proposed 6205-ZZ. The buyer can remove access. Removal blocks subsequent reads and decisions. It does not undo a previously recorded decision.

## Verification and deployment limits

Run `mvn -f backend/pom.xml test` and `npm run build` in the respective directories. For the browser test, provide playwright-core on NODE_PATH, CHROMIUM_PATH, DEMO_ORIGIN, DEMO_API (loopback origin of the local API, default http://127.0.0.1:18441) and the test server's TECHNICIAN_INVITE. Run `node frontend/tests/browser/accounts.cjs` against an isolated build with matching VITE_API and FRONTEND_URL. It creates test data.

The API uses POST /auth/register, POST /auth/login, GET /auth/me and POST /auth/logout. Include cookies and X-PartSaathi set to 1 on writes. The frontend sends X-Account to detect account changes in other tabs. The X-Workspace header selects one of the workspaces granted by the authenticated session. It never supplies the account ID. Existing buyer and supplier rows retain their default workspace. Technician identities are separate. Each browser tab stores its selected workspace and active request IDs independently. GET and PUT /sos/{id}/technician are owner-only. PUT takes a username, with an empty string for removal.

The prototype uses salted PBKDF2-HMAC-SHA256 with 600,000 iterations and a custom header on writes under an exact-origin CORS policy. See the [OWASP password guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) and [OWASP CSRF guidance](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html). Sessions expire after 30 minutes of inactivity. Active polling counts as activity. Login and registration share a per-process limit of 20 attempts per source IP per minute.

Before deployment, replace the reusable technician invitation with individual expiring invitations, configure TLS and Secure cookies, review rate limits behind proxies, move schema changes into migrations, and verify organization ownership. New accounts use a placeholder distance of zero. Historical demo suppliers cannot sign in. This branch has no password recovery, verified contact method, payments, or message delivery. Use synthetic data for testing.

## Account lists

Supplier inbox and Request history refresh every ten seconds while visible. Search for part text or an exact SOS number, filter by status, and use Older and Newer to page through results. The supplier sees their own response only. Open matching requests appear when the dispatch wave unlocks. Closed requests remain visible to suppliers who replied, including the selected supplier. The buyer sees the lowest eligible quote while open and the chosen price after acceptance. Waiting means there is no eligible positive quote yet.

GET /sos/inbox and GET /sos/history take optional q, status and before parameters. The server restricts access to the signed-in role and derives the account ID from the session. Use the next cursor from the response as before for the following page. The buyer history covers requests made by this account, including earlier sessions. There is no historical demo-account import or automatic external delivery.
