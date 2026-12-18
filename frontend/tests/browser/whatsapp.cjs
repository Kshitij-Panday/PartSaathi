// Run only with a disposable, loopback PostgreSQL database. Never contacts Meta.
const assert = require("node:assert/strict");
const { randomUUID, createHmac } = require("node:crypto");
const { spawn } = require("node:child_process");
const { once } = require("node:events");
const { createServer } = require("node:http");
const { readFileSync } = require("node:fs");
const { setTimeout: wait } = require("node:timers/promises");
const { chromium } = require("playwright-core");
const env = process.env;
assert.match(env.SPRING_DATASOURCE_URL || "", /^jdbc:postgresql:\/\/127\.0\.0\.1:\d+\/wa_test_[a-z0-9]+$/);
const host = "127.0.0.1", origin = "http://127.0.0.1:18440", api = "http://127.0.0.1:18441";
const run = randomUUID().slice(0, 8), password = randomUUID(), secret = randomUUID();
const phone = "1555010" + String(Date.now()).slice(-4);
const supplier = "supplier" + run, buyer = "buyer" + run, part = "PUMP-" + run.toUpperCase();
const sent = [], issues = [];
let backend, browser;
const ui = createServer((req, res) => {
  if (req.url === "/favicon.ico") return res.writeHead(204).end();
  const file = req.url === "/" ? "/index.html" : req.url;
  if (!/^\/(index.html|assets\/[\w.-]+)$/.test(file)) return res.writeHead(404).end();
  const types = {html:"text/html", js:"application/javascript", css:"text/css", wasm:"application/wasm"};
  res.setHeader("Content-Type", types[file.split(".").pop()] || "application/octet-stream");
  res.end(readFileSync(env.TEST_DIST + file));
});
const provider = createServer(async (req, res) => {
  let data = "";
  for await (const chunk of req) data += chunk;
  sent.push(JSON.parse(data));
  res.end(JSON.stringify({messages:[{id:"wamid.mock." + sent.length}]}));
});
async function stop() {
  if (!backend || backend.exitCode != null) return;
  const done = once(backend, "exit");
  backend.kill();
  await done;
  backend = null;
}
async function start(binding = "") {
  await stop();
  backend = spawn("java", ["-jar", env.SPRING_JAR, "--server.address=" + host,
    "--server.port=18441", "--FRONTEND_URL=" + origin,
    "--whatsapp.graph-api-base-url=http://127.0.0.1:" + provider.address().port,
    "--whatsapp.wave-poll-ms=1000"], {
    windowsHide: true, stdio: ["ignore", "inherit", "inherit"],
    env: {...env, WHATSAPP_ENABLED: String(!!binding), WHATSAPP_PHONE_NUMBER_ID:"98765",
      WHATSAPP_BUSINESS_ACCOUNT_ID:"123", WHATSAPP_VERIFIED_SUPPLIERS:binding,
      WHATSAPP_ACCESS_TOKEN:randomUUID(), WHATSAPP_APP_SECRET:secret}
  });
  for (let i = 0; i < 150 && backend.exitCode == null; i++) {
    if ((await fetch(api + "/auth/me").catch(() => null))?.status === 401) return;
    await wait(200);
  }
  throw Error("Spring failed to start");
}
async function post(path, data, cookie = "") {
  const r = await fetch(api + path, {method:"POST", headers:{"Content-Type":"application/json",
    "X-PartSaathi":"1", cookie}, body:JSON.stringify(data)});
  assert.ok(r.ok, path + " returned " + r.status);
  return {data:await r.json(), cookie:r.headers.get("set-cookie")?.split(";")[0]};
}
async function webhook(id, text, context) {
  const body = JSON.stringify({object:"whatsapp_business_account", entry:[{id:"123",changes:[
    {field:"messages",value:{metadata:{phone_number_id:"98765"},messages:[
      {from:phone, id, type:"text", text:{body:text}, context:{id:context}}]}}]}]});
  const signature = createHmac("sha256", secret).update(body).digest("hex");
  const r = await fetch(api + "/webhooks/whatsapp", {method:"POST", body,
    headers:{"Content-Type":"application/json","X-Hub-Signature-256":"sha256="+signature}});
  assert.equal(r.status, 200);
}
const button = (p,name) => p.getByRole("button", {name, exact:true});
async function login(username, feed) {
  const page = await browser.newPage();
  page.setDefaultTimeout(8000);
  page.on("pageerror", e => issues.push(e.message));
  page.on("console", m => {
    if (m.type() === "error" && !m.text().includes("401")) issues.push(m.location().url + " " + m.text());
  });
  page.on("response", r => {
    if (r.status() >= 400 && !(r.status() === 401 && r.url().endsWith("/auth/me")))
      issues.push(r.status() + " " + r.url());
  });
  await page.goto(origin);
  await page.locator("[name=username]").fill(username);
  await page.locator("[name=password]").fill(password);
  await button(page,"Sign in").click();
  await button(page,feed).click();
  return page;
}
(async () => {
  await Promise.all([ui,provider].map(async server => {
    server.listen(server === ui ? 18440 : 0, host);
    await once(server,"listening");
  }));
  await start();
  if (env.RUN_ACCOUNT_REGRESSION === "true") {
    const child = spawn(process.execPath, [require.resolve("./accounts.cjs")],
      {env:{...env, DEMO_ORIGIN:origin}, windowsHide:true, stdio:"inherit"});
    assert.equal((await once(child,"exit"))[0], 0);
  }
  const s = await post("/auth/register", {username:supplier, password, role:"supplier"});
  const b = await post("/auth/register", {username:buyer, password, role:"buyer"});
  const sellerId = s.data.sellerId;
  await post("/inventory", {sellerId, partNumber:part, quantity:2, price:500}, s.cookie);
  await post("/sos", {text:part}, b.cookie);
  const binding = [sellerId,supplier,phone].join(":");
  await start(binding);
  const auth = await post("/auth/login", {username:buyer,password});
  const order = await post("/sos", {text:part}, auth.cookie);
  await wait(2200);
  assert.equal(sent.length, 1, "Historical SOS or repeated poll caused unexpected send count");
  assert.equal(sent[0].to, phone);
  const ref = sent[0].template.components[0].parameters[0].text;
  assert.match(ref, /^PS-[A-Z0-9]{10}$/);
  const id = "wamid.in." + run;
  await webhook(id, "YES " + ref + " 451", "wamid.mock.1");
  if (env.RUN_HYBRID === "true") env.HYBRID_SEARCH_URL = "http://127.0.0.1:18452";
  await start(binding);
  await webhook(id, "NO", "wamid.mock.1");
  browser = await chromium.launch({executablePath:env.CHROMIUM_PATH,headless:true});
  const inbox = await login(supplier,"Supplier inbox");
  const history = await login(buyer,"Request history");
  const open = "Open SOS " + order.data.id;
  for (const [page,status] of [[inbox,"Quoted"],[history,"Quotes received"]]) {
    const row = page.locator("article").filter({has:button(page,open)});
    await row.getByText(status, {exact:true}).waitFor();
    assert.match(await row.innerText(), /451/);
  }
  await button(history,open).click();
  await button(history,"Accept Offer").click();
  const accepted = history.waitForResponse(r => r.url().includes("/accept/") && r.request().method() === "POST");
  await button(history.getByRole("dialog"),"Accept Offer").click();
  assert.equal((await (await accepted).json()).accepted, sellerId);
  await inbox.reload();
  await inbox.locator("article").filter({has:button(inbox,open)}).getByText("Accepted",{exact:true}).waitFor();
  assert.equal(sent.length, 1);
  const again = await post("/auth/login", {username:buyer,password});
  const another = await post("/sos", {text:part}, again.cookie);
  await wait(1500);
  assert.equal(sent.length, 2);
  await webhook("wamid.no." + run, "NO", "wamid.mock.2");
  await inbox.reload();
  const declined = inbox.locator("article").filter({has:button(inbox,"Open SOS " + another.data.id)});
  await declined.getByText("Declined",{exact:true}).waitFor();
  await history.reload();
  await button(history,"Request history").click();
  const waiting = history.locator("article").filter({has:button(history,"Open SOS " + another.data.id)});
  await waiting.getByText("Waiting",{exact:true}).waitFor();
  assert.equal(sent.length, 2);
  if (env.RUN_HYBRID === "true") {
    await button(history,"Part & Alternative Search").click();
    await history.locator("#inventory-search-part").fill("motor bearing");
    const fallback = history.waitForResponse(r=>r.url().endsWith("/inventory/search") && r.request().method()==="POST");
    await history.getByRole("button",{name:/Search Exact/}).click();
    const data = await (await fallback).json();
    assert.equal(data.semanticStatus,"UNAVAILABLE");
    assert(data.results.length);
    await history.getByText(/AI ranking unavailable/).waitFor();
    console.log("PASS browser fallback with local AI port offline");
  }
  assert.deepEqual(issues, []);
  console.log("PASS", run, "signed quote, restart, replay, both feeds, acceptance, decline, two local sends");
})().catch(e => {console.error(e, issues); process.exitCode=1;}).finally(async () => {
  await browser?.close();
  await stop();
  provider.close();
  ui.close();
});
