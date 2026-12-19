// Run against an isolated, seeded test database. Creates disposable accounts, an inventory batch and two SOS requests.
const { chromium } = require("playwright-core");
const assert = require("node:assert/strict");
const { randomUUID } = require("node:crypto");
const origin = process.env.DEMO_ORIGIN || "http://127.0.0.1:5183";
const suffix = randomUUID().slice(0, 8);
const password = randomUUID();
const button = (p, name) => p.getByRole("button", { name, exact: true });
(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
  const errors = [];
  async function account(role) {
    const p = await browser.newPage();
    p.setDefaultTimeout(6000);
    p.on("pageerror", e => errors.push(e.message));
    p.on("response", r => {
      if (r.status() >= 400 && !r.url().endsWith("/auth/me")) console.error(r.status(), r.url());
    });
    await p.goto(origin);
    if (role === "technician") {
      const api = process.env.DEMO_API || "http://127.0.0.1:18441";
      assert.match(api, /^http:\/\/127\.0\.0\.1:\d+$/);
      const res = await p.request.post(api + "/auth/technician-invitations/redeem", {
        headers: { "X-PartSaathi": "1" }, maxRedirects: 0,
        data: { username: role + suffix, password, invitation: process.env.TECHNICIAN_INVITE },
      });
      assert.equal(res.status(), 200);
      await p.reload();
    } else {
      await button(p, "Create account").click();
      assert.equal(await p.locator("[name=role],[name=invitation]").count(), 0);
      await p.setViewportSize({width:390,height:844});
      assert(await p.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
      await p.setViewportSize({width:1280,height:900});
      await p.getByLabel("Email address").fill(role + suffix + "@example.org");
      await p.getByLabel("Mobile number").fill("+91 " + (role === "buyer" ? "81" : "82")
        + String(parseInt(suffix, 16) % 100000000).padStart(8, "0"));
      await p.locator("[name=username]").fill(role + suffix);
      await p.locator("[name=password]").fill(password);
      await button(p, "Register").click();
      if (role === "supplier") await button(p, "Supplier").click();
    }
    await button(p, "Sign out").waitFor();
    if (role === "technician") assert.equal(await button(p, "Supplier").count(), 0);
    console.log(role, "registered");
    return p;
  }
  try {
    const supplier = await account("supplier");
    await supplier.locator("#inv-part-number").waitFor();
    assert.equal(await supplier.locator("#demo-seller-select").count(), 0);
    await supplier.goto(origin + "/#new-sos");
    await supplier.reload();
    await supplier.locator("#inv-part-number").waitFor();
    const csvName = "stock-" + suffix + ".csv";
    const preview = supplier.waitForResponse(r => r.url().endsWith("/import/preview") && r.request().method() === "POST");
    await supplier.locator("#bulk-import-file-input").setInputFiles({
      name: csvName, mimeType: "text/csv", buffer: Buffer.from("Part Number,Quantity,Price\n6305-2RS,5,240\n"),
    });
    const batch = await (await preview).json();
    assert.equal(batch.summary.validNewCount, 1);
    const confirmation = supplier.waitForResponse(r => r.url().endsWith("/import/" + batch.batchId + "/confirm")
      && r.request().method() === "POST");
    await supplier.getByRole("button", { name: /Confirm & Commit Selected Rows/ }).click();
    assert.equal((await (await confirmation).json()).insertedCount, 1);
    await supplier.getByText(/1 inserted, 0 updated/).waitFor();
    await supplier.reload();
    await supplier.locator("table").getByText(csvName, {exact: true}).waitFor();
    await supplier.locator("table").getByText("6305-2RS", {exact: true}).first().waitFor();
    console.log("Authenticated CSV preview, commit, history and stock verified");
    const tech = await account("technician");
    const buyer = await account("buyer");
    async function search(query) {
      await buyer.locator("#inventory-search-part").fill(query);
      const response = buyer.waitForResponse(r => r.url().endsWith("/inventory/search")
        && r.request().method() === "POST");
      await buyer.getByRole("button", {name:/Search Exact/}).click();
      const r = await response;
      assert.equal(r.status(), 200);
      await buyer.getByText("Results for “" + query + "”", {exact:true}).waitFor();
      return r.json();
    }
    if (process.env.RUN_HYBRID === "true") {
      await button(buyer,"Part & Alternative Search").click();
      const missing = await search("6206-2RS");
      assert.deepEqual(missing.identifiers, ["6206-2RS"]);
      assert.deepEqual(missing.results, []);
      assert.equal(missing.semanticStatus, "NOT_NEEDED");
      await buyer.getByText("No available stock matches this search").waitFor();
      assert.equal(await buyer.locator("tbody tr").count(), 0);
      // A new SOS for the requested number is still allowed, never one for a different part.
      await button(buyer,"Raise SOS for 6206-2RS").waitFor();
      assert.equal(await button(buyer,"Raise SOS for 6205-2RS").count(), 0);

      const shielded = await search("6205-ZZ");
      assert.deepEqual(shielded.results.map(r => [r.partNumber, r.classification]), [["6205-ZZ", "EXACT"]]);
      await buyer.getByText("Exact match", {exact:true}).waitFor();
      await button(buyer,"Raise SOS for 6205-ZZ").waitFor();

      await supplier.locator("#inv-part-number").fill("6206-2RS");
      await supplier.locator("#inv-category").selectOption("BEARING");
      await supplier.locator("#inv-manufacturer").fill("SKF");
      await supplier.locator("#inv-description").fill("Rubber sealed industrial motor bearing");
      await supplier.locator("#inv-quantity").fill("5");
      await button(supplier,"Add Inventory Item").click();
      await supplier.locator("table").getByText("6206-2RS",{exact:true}).first().waitFor();
      const stockedBearing = await search("6206-2RS");
      assert.deepEqual(stockedBearing.results.map(r => [r.partNumber, r.classification, r.quantity]),
        [["6206-2RS", "EXACT", 5]]);
      await buyer.locator("tbody tr").filter({hasText:"6206-2RS"}).getByText("Exact match").waitFor();
      await button(buyer,"Raise SOS for 6206-2RS").waitFor();

      for (const query of ["bearing for industrial machinery", "SKF bearing 6205"]) {
        const response = await search(query);
        assert.equal(response.semanticStatus, "RANKED");
        assert(response.results.some(r => r.partNumber === "6205-2RS"));
        assert.equal(response.results.some(r => r.partNumber === "6206-2RS"), query.startsWith("bearing"));
        assert(response.results.every(r => r.classification === "RELATED"));
        assert.equal(await buyer.getByText("Related · fit unverified", {exact:true}).count(), response.results.length);
        assert.equal(await buyer.getByRole("button",{name:/Raise SOS for /}).count(),0);
      }
      const exact = await search("6205-2RS");
      assert.equal(exact.results[0].classification,"EXACT");
      assert.equal(await button(buyer,"Raise SOS for 6205-2RS").count(),3);
      assert.equal(await buyer.getByText("Exact match",{exact:true}).count(),3);
      assert(!exact.results.some(row => row.partNumber==="6206-2RS"));
      const held = exact.results.find(row=>row.partNumber==="6205-ZZ");
      assert.equal(held.classification,"POTENTIAL_FUNCTIONAL_ALTERNATIVE");
      assert(held.approvalRequired);
      await buyer.getByText("Technician Approval Required",{exact:true}).waitFor();
      assert.equal(await button(buyer,"Raise SOS for 6205-ZZ").count(),0);
      const compact = await search("62052RS");
      assert(compact.results.length > 0 && compact.results.every(r =>
        r.classification === "RELATED" && r.partNumber === "6205-2RS"));
      assert.equal(await buyer.getByRole("button",{name:/Raise SOS for /}).count(),0);
      // Exercise the UI guard independently. A mixed response must never promote
      // the related row just because a different row is exact.
      await buyer.route("**/inventory/search", route => route.fulfill({json:{
        ...stockedBearing, results:[stockedBearing.results[0], compact.results[0]]
      }}), {times:1});
      await search("mixed results UI fixture");
      await button(buyer,"Raise SOS for 6206-2RS").waitFor();
      assert.equal(await button(buyer,"Raise SOS for 6205-2RS").count(),0);
      assert.equal(await buyer.getByText("Related · fit unverified",{exact:true}).count(),1);

      const related = await search("rubber sealed industrial motor bearing");
      assert.equal(related.semanticStatus,"RANKED");
      assert(related.results.some(r => r.partNumber==="6206-2RS"));
      assert(related.results.every(r => /^Seller \d+$/.test(r.sellerName)));
      assert.equal(await buyer.getByRole("button",{name:/Raise SOS for /}).count(),0);
      await buyer.getByLabel("Manufacturer filter").fill("SKF");
      await buyer.getByLabel("Category filter").selectOption("BEARING");
      const filtered = await search("sealed bearing");
      assert.deepEqual(filtered.results.map(r=>r.partNumber),["6206-2RS"]);
      await buyer.getByLabel("Category filter").selectOption("BELT");
      assert.deepEqual((await search("SKF bearing")).results,[]);
      console.log("PASS authenticated exact, semantic ranking, filters, exclusion and approval gate");
    }
    await buyer.goto(origin + "/#new-sos");
    await buyer.locator("#sos-label-image-input").waitFor({ state: "attached" });
    await buyer.locator("#sos-part-input").fill("6205-2RS");
    const created = buyer.waitForResponse(r => r.url().endsWith("/sos") && r.request().method() === "POST");
    await buyer.locator('button[type="submit"]').click();
    const { id } = await (await created).json();
    await buyer.getByLabel("Technician username").fill("technician" + suffix);
    await button(buyer, "Assign").click();
    await buyer.getByText("Assigned to @technician" + suffix, { exact: false }).waitFor();
    assert.equal(await button(buyer, "Approve Alternative").count(), 0);
    await tech.locator("#sos-alt-lookup-id").fill(String(id));
    await button(tech, "Load SOS Alternatives").click();
    const decided = tech.waitForResponse(r => r.url().endsWith("/decision") && r.request().method() === "POST");
    await button(tech, "Approve Alternative").first().click();
    assert.equal((await decided).status(), 200);
    await button(buyer, "Remove").click();
    await buyer.getByText("No technician assigned", { exact: false }).waitFor();
    await button(buyer, "Sign out").click();
    await buyer.locator("[name=username]").fill("buyer" + suffix);
    await buyer.locator("[name=password]").fill(password);
    await button(buyer, "Sign in").click();
    await button(buyer, "Sign out").waitFor();
    console.log("SOS", id, "assigned, approved, revoked and re-login verified");
    const part = "PUMP-" + suffix.toUpperCase();
    await supplier.locator("#inv-part-number").fill(part);
    await supplier.locator("#inv-description").fill("Industrial coolant pump");
    await supplier.locator("#inv-quantity").fill("3");
    const stocked = supplier.waitForResponse(r => r.url().endsWith("/inventory") && r.request().method() === "POST");
    await supplier.locator('button[type="submit"]').click();
    const item = await (await stocked).json();
    assert.equal(item.quantity, 3);
    await button(buyer,"Part & Alternative Search").click();
    assert.equal((await search(part)).results[0].quantity,3);
    await button(buyer,"Raise SOS for " + part).click();
    assert.equal(await buyer.locator("#sos-part-input").inputValue(),part);
    const order = buyer.waitForResponse(r => r.url().endsWith("/sos") && r.request().method() === "POST");
    await buyer.locator('button[type="submit"]').click();
    const request = await (await order).json();
    const open = "Open SOS " + request.id;
    await button(supplier, "Supplier inbox").click();
    await supplier.getByLabel("Request status").selectOption("Needs reply");
    await supplier.getByLabel("Search requests").fill(part.toLowerCase());
    await button(supplier, open).click();
    await button(buyer, "Request history").click();
    await buyer.reload();
    await button(buyer, open).waitFor();
    await buyer.getByLabel("Search requests").fill("no-such-part");
    await buyer.getByText("No matching requests").waitFor();
    await button(buyer, "Reset filters").click();
    await supplier.locator("#console-price-input").fill("1350.75");
    await button(supplier, "Send Yes Quote").click();
    await buyer.locator("article").getByText("Quotes received", { exact: true }).waitFor({ timeout: 15000 });
    await button(buyer, open).click();
    const writes = [];
    buyer.on("request", r => {
      if (r.method() === "POST" && r.url().includes("/accept/")) writes.push(r.url());
    });
    await button(buyer, "Accept Offer").click({ timeout: 10000 });
    const accepted = buyer.waitForResponse(r => r.url().includes("/accept/") && r.request().method() === "POST");
    await button(buyer.getByRole("dialog"), "Accept Offer").click();
    const acceptedOrder = await (await accepted).json();
    assert.equal(acceptedOrder.accepted, item.sellerId);
    const winner = acceptedOrder.offers.find(o => o.seller === item.sellerId);
    const review = buyer.getByRole("region", { name: "Payment confirmation" });
    const next = button(buyer, "Confirm and Continue to Delivery");
    const tracking = p => p.getByRole("region", { name: "Simulated delivery" });
    await review.getByText("Demo mode — no payment collected", {exact:true}).waitFor();
    for (const value of [part, "Industrial coolant pump", winner.name, "SOS #" + request.id, "₹1,350.75"]) {
      await review.getByText(value, {exact:true}).waitFor();
    }
    assert.equal(await tracking(buyer).count(), 0);
    await tracking(supplier).waitFor({ timeout: 12000 });
    const firstTrip = await (await supplier.request.get(
      (process.env.DEMO_API || "http://127.0.0.1:18441") + "/api/deliveries/order/" + request.id,
      {headers: {"X-Workspace":"supplier"}})).json();
    await buyer.setViewportSize({width:390,height:844});
    await buyer.reload();
    await review.getByText("₹1,350.75", {exact:true}).waitFor();
    assert(await buyer.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
    const trip = buyer.waitForResponse(r => r.url().endsWith("/api/deliveries/order/" + request.id));
    await next.dblclick();
    await tracking(buyer).waitFor();
    assert.deepEqual((await (await trip).json()).rider, firstTrip.rider);
    await buyer.reload();
    await tracking(buyer).getByRole("img").waitFor();
    assert.equal(await review.count(), 0);
    assert.equal(writes.length, 1);
    await buyer.setViewportSize({width:1280,height:900});
    console.log("Buyer quote review, refresh, double-click, one acceptance and same rider verified");
    await tracking(buyer).getByText("Delivered", { exact: true }).waitFor({ timeout: 70000 });
    await tracking(supplier).getByText("Delivered", { exact: true }).waitFor();
    console.log("Simulated delivery visible on both sides through completion");
    const refreshed = supplier.waitForResponse(r => r.url().includes("/inventory/seller/") && r.request().method() === "GET");
    await supplier.goto(origin + "/#inventory");
    assert.equal((await (await refreshed).json()).find(i => i.id === item.id).quantity, 2);
    await button(supplier, "Supplier inbox").click();
    await supplier.locator("article").getByText("Accepted", { exact: true }).first().waitFor();
    await button(buyer, "Sign out").click();
    const fresh = await browser.newPage();
    await fresh.goto(origin + "/#history");
    await fresh.locator("[name=username]").fill("buyer" + suffix);
    await fresh.locator("[name=password]").fill(password);
    await button(fresh, "Sign in").click();
    await fresh.getByLabel("Request status").selectOption("Accepted");
    await button(fresh, open).waitFor();
    await fresh.setViewportSize({width:390,height:844});
    assert(await fresh.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
    console.log("Inbox, filtered history, fresh login, mobile width, quote and reservation verified");
    assert.deepEqual(errors, []);
  } finally {
    if (errors.length) console.error(errors);
    await browser.close();
  }
})().catch(e => { console.error(e); process.exitCode = 1; });
