# Browser regression checks

Run from the repository root with Java 21, Maven, Node, a local Chromium executable and Playwright Core. The runner uses a fresh in-memory Spring Boot instance per suite. It requires ports 18440 and 18441 on loopback. It prevents test traffic to other origins.

```sh
mvn -f backend/pom.xml package
npm --prefix frontend ci
VITE_API=http://127.0.0.1:18441 npm --prefix frontend run build
tools=$(mktemp -d)
npm install --prefix "$tools" --no-save --ignore-scripts playwright-core@1.66.0
export NODE_PATH="$tools/node_modules"
export CHROMIUM_PATH=/path/to/chromium
node frontend/tests/browser/run.cjs stage2
```

Stage 2 tests supplier changes, failure recovery, out-of-order loads, edits in flight and inventory CRUD at desktop and mobile widths. The runner fails on page errors, unexpected traffic counts or incorrect UI state. Rebuild the frontend with the deployment API origin before publishing.

Run `node frontend/tests/browser/run.cjs stage3` for SOS selection, delayed responses, alternatives retry, decision, acceptance and reload checks.

Run `node frontend/tests/browser/run.cjs stage4` to check the exact search code, edit, submit and reset path at desktop and mobile widths.
