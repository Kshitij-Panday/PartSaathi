// Use a fresh local test database. Creates two suppliers and a register batch.
const { chromium } = require("playwright-core");
const assert = require("node:assert/strict");
const { randomUUID } = require("node:crypto");
const { spawn } = require("node:child_process");
const { once } = require("node:events");
const { setTimeout: pause } = require("node:timers/promises");
const path = require("node:path");
const env = process.env;
assert.match(env.SPRING_DATASOURCE_URL || "", /^jdbc:postgresql:\/\/127\.0\.0\.1:\d+\/ocr_test_[a-z0-9]+$/);
const origin = "http://127.0.0.1:18440", api = "http://127.0.0.1:18441";
const run = randomUUID().slice(0,8), password = randomUUID();
const button = (p,name) => p.getByRole("button", { name, exact:true });
const issues = [];
let app, browser, server;

async function stop() {
  if (!app || app.exitCode !== null) return;
  const done = once(app,"exit");
  app.kill();
  await done;
}
async function start() {
  await stop();
  app = spawn("java", ["-jar", env.SPRING_JAR, "--server.address=127.0.0.1",
    "--server.port=18441", "--FRONTEND_URL="+origin, "--whatsapp.enabled=false"],
    {windowsHide:true, stdio:"inherit"});
  for (let i=0; i<240 && app.exitCode === null; i++) {
    if ((await fetch(api+"/auth/me").catch(()=>null))?.status === 401) return;
    await pause(250);
  }
  throw Error("Backend startup failed");
}
async function account(n, register=true) {
  const p = await browser.newPage({viewport:{width:1400,height:900}});
  p.setDefaultTimeout(15000);
  p.on("pageerror", e=>issues.push(e.message));
  p.on("response", r=>{
    if (r.status() >= 400 && !r.url().endsWith("/auth/me")) issues.push([r.url(),r.status()]);
  });
  p.on("console", m=>{
    if (m.type()==="error" && !/401|CleanUnusedInitializersAndNodeArgs/.test(m.text())) issues.push(m.location().url+" "+m.text().slice(0,150));
  });
  await p.goto(origin);
  if (register) {
    await button(p,"Create account").click();
    assert.equal(await p.locator("[name=role]").count(),0);
  }
  await p.locator("[name=username]").fill("ocr"+run+n);
  await p.locator("[name=password]").fill(password);
  await button(p,register?"Register":"Sign in").click();
  await button(p,"Supplier").click();
  await p.locator("#inv-part-number").waitFor();
  p.sid = (await (await p.request.get(api+"/auth/me")).json()).sellerId;
  return p;
}
async function image(p) {
  // Synthetic printed register. Exercise the real model in Edge.
  return Buffer.from(await p.evaluate(()=>{
    const canvas=document.createElement("canvas");
    canvas.width=1120; canvas.height=380;
    const ctx=canvas.getContext("2d");
    ctx.fillStyle="#fff"; ctx.fillRect(0,0,1120,380);
    ctx.fillStyle="#111"; ctx.font="32px Arial";
    [["Part No","Make","Qty","Rate"],["6205-2RS","SKF","12","245"],["6206-ZZ","NTN","7","350"]]
      .forEach((row,i)=>row.forEach((t,j)=>ctx.fillText(t,50+j*265,75+i*105)));
    return canvas.toDataURL().split(",")[1];
  }),"base64");
}
async function inventory(p) {
  const res = await p.request.get(api+"/inventory/seller/"+p.sid,{headers:{"X-Workspace":"supplier"}});
  assert.equal(res.status(),200);
  return res.json();
}

(async()=>{
  const {preview}=await import("vite");
  server=await preview({configFile:false,root:path.resolve(__dirname,"../.."),build:{outDir:env.TEST_DIST},
    preview:{port:18440,host:"127.0.0.1",strictPort:true}});
  await start();
  browser=await chromium.launch({executablePath:env.CHROMIUM_PATH,headless:true});
  const p=await account(1), other=await account(2);
  await button(p,"Paper Register OCR").click();
  await p.getByLabel("Register image").setInputFiles({name:"stock-"+run+".png",mimeType:"image/png",buffer:await image(p)});
  const rotate=button(p,"Rotate 90°");
  for(let i=0;i<4;i++) await rotate.click();
  const before=Date.now();
  await button(p,"Read register").click();
  const table=p.getByRole("table",{name:"Review extracted inventory"});
  await table.or(p.locator(".register [role=alert]")).first().waitFor({timeout:120000});
  if (!await table.isVisible()) throw Error(await p.locator(".register [role=alert]").first().innerText());
  const cells=await table.locator("tbody input.input").evaluateAll(nodes=>nodes.map(el=>el.value));
  console.log("OCR",run,Date.now()-before,"ms",cells.join("|"));
  assert.deepEqual(cells,["6205-2RS","SKF","12","245","6206-ZZ","NTN","7","350"]);
  assert.equal(await table.locator("input:checked").count(),0);
  await p.setViewportSize({width:390,height:844});
  assert(await p.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth), "Mobile overflow");
  await p.setViewportSize({width:1400,height:900});
  await p.getByLabel("Map Make").selectOption("ignore");
  await p.getByLabel("Map Make").selectOption("manufacturer");
  const qty=p.getByLabel("Qty row 1"), review=p.getByLabel("Reviewed row 1");
  await qty.fill("");
  assert.ok(await review.isDisabled());
  await qty.fill("13");
  await review.check();
  await p.getByLabel("Part No row 2").fill("6205-2RS");
  await p.getByText("Duplicate part",{exact:true}).waitFor();
  await p.getByLabel("Reviewed row 2").check();
  const response=p.waitForResponse(r=>r.url().endsWith("/import/preview")&&r.request().method()==="POST");
  await button(p,"Preview import (2)").click();
  const res=await response;
  assert.equal(res.status(),200);
  const batch=await res.json();
  assert.equal(batch.rows[1].previewStatus,"DUPLICATE_IN_FILE");
  assert.equal(batch.rows[0].quantity,13);
  async function importedStock(page) {
    const response = await page.request.post(api+"/inventory/search", {
      headers:{"X-PartSaathi":"1"}, data:{query:"6205-2RS",manufacturer:"SKF"}
    });
    assert.equal(response.status(),200);
    return (await response.json()).results.filter(item=>item.sellerName==="Seller "+p.sid);
  }
  assert.deepEqual(await importedStock(other),[]);
  assert.equal((await inventory(p)).length,0);
  assert.equal(JSON.parse(batch.rows[0].rawRowData["OCR Evidence"]).cells[2].original,"12");
  const url=api+"/inventory/import/"+batch.batchId;
  assert.equal((await other.request.get(url+"?sellerId="+p.sid)).status(),403);
  assert.ok([403,404].includes((await other.request.get(url+"?sellerId="+other.sid)).status()));
  assert.equal((await other.request.post(url+"/confirm",{headers:{"X-PartSaathi":"1"},
    data:{sellerId:p.sid,selectedRowNumbers:[1]}})).status(),403);
  const confirmed=p.waitForResponse(r=>r.url().endsWith("/confirm")&&r.request().method()==="POST");
  await p.getByRole("button",{name:/Confirm & Commit Selected Rows/}).click();
  assert.equal((await (await confirmed).json()).insertedCount,1);
  await p.getByText(/1 inserted, 0 updated/).waitFor();
  await p.reload();
  await p.locator("table").getByText("6205-2RS",{exact:true}).first().waitFor();
  await p.close(); await other.close();
  await start();
  const fresh=await account(1,false);
  const stock=await inventory(fresh);
  assert.equal(stock.length,1);
  assert.equal(stock[0].quantity,13);
  assert.equal(stock[0].manufacturer,"SKF");
  await fresh.getByText(batch.fileName,{exact:true}).first().waitFor();
  await button(fresh,"View Details").first().click();
  await fresh.getByText("Register source",{exact:true}).first().click();
  await fresh.getByText(/12 .* 13/).first().waitFor();
  const second=await account(2,false);
  assert.equal((await importedStock(second))[0].quantity,13);
  assert.deepEqual(await inventory(second),[]);
  assert.equal((await (await second.request.get(api+"/inventory/import/seller/"+second.sid,{headers:{"X-Workspace":"supplier"}})).json()).length,0);
  if (env.TEST_XLSX) {
    const preview=second.waitForResponse(r=>r.url().endsWith("/import/preview") && r.request().method()==="POST");
    await second.locator("#bulk-import-file-input").setInputFiles(env.TEST_XLSX);
    assert.equal((await (await preview).json()).summary.validNewCount,1);
    await button(second,"Cancel Batch").click();
    await second.getByText(/cancelled. Inventory/).waitFor();
  }
  const part="REG"+run.toUpperCase();
  await second.locator("#inv-part-number").fill(part);
  await second.locator("#inv-quantity").fill("4");
  await button(second,"Add Inventory Item").click();
  await button(second,"Edit").first().click();
  await second.locator("#inv-quantity").fill("6");
  await button(second,"Save Inventory Changes").click();
  await button(second,"Add Inventory Item").waitFor();
  assert.equal((await inventory(second))[0].quantity,6);
  await button(second,"Part & Alternative Search").click();
  await second.locator("#inventory-search-part").fill(part);
  await second.getByRole("button",{name:/Search Exact/}).click();
  await second.getByText(part,{exact:true}).first().waitFor();
  assert.equal(await second.locator("tbody tr td strong").last().textContent(),"6");
  if (env.RUN_SEARCH_OCR) {
    await second.getByText("Search from a label photo").click();
    await second.locator("#sos-label-image-input").setInputFiles({
      name:"label.png",mimeType:"image/png",buffer:await image(second)
    });
    await button(second,"Scan Label with PaddleOCR").click();
    const text=second.locator("#ocr-extracted-text");
    await text.waitFor({timeout:120000});
    assert.ok((await text.inputValue()).length>0);
    await text.fill("SKF 6205-2RS");
    await button(second,"Use in search").click();
    assert.equal(await second.locator("#inventory-search-part").inputValue(),"SKF 6205-2RS");
    await second.getByRole("button",{name:/Search Exact/}).click();
    await second.locator("tbody").getByText("6205-2RS",{exact:true}).first().waitFor();
    await second.locator("tbody tr").filter({hasText:"SKF"}).filter({hasText:"13"}).first().waitFor();
    console.log("PASS reviewed label OCR and confirmed paper stock search");
  }
  await button(second,"Supplier Inventory Workspace").click();
  await button(second,"Deactivate").first().click();
  await button(second,"Deactivate Item").click();
  await button(second,"Deactivate").first().waitFor({state:"hidden"});
  assert.deepEqual(await inventory(second),[]);
  await button(second,"Sign out").click();
  await button(second,"Sign in").waitFor();
  assert.equal((await second.request.get(api+"/sos/inbox")).status(),401);
  assert.deepEqual(issues,[]);
  console.log("PASS register review, authorization, preview, duplicate, explicit import, history and restart");
})().catch(e=>{console.error(e,issues);process.exitCode=1}).finally(async()=>{
  await browser?.close();await stop();await server?.httpServer.close();
});
