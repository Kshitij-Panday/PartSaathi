const fs = require("fs"),
  path = require("path"),
  http = require("http"),
  { spawn } = require("child_process"),
  { chromium } = require("playwright-core");
const [task = "stage2"] = process.argv.slice(2);
if (!/^stage[234]$/.test(task))
  throw Error("Expected stage2, stage3 or stage4");
const dir = path.resolve(__dirname, "../../dist");
const js = fs.readFileSync(
  path.join(
    dir,
    "assets",
    fs
      .readdirSync(path.join(dir, "assets"))
      .find((f) => f.startsWith("index") && f.endsWith(".js")),
  ),
);
console.log(
  task,
  "JS bytes",
  js.length,
  "gzip",
  require("zlib").gzipSync(js).length,
);
const origin = "http://127.0.0.1:18440",
  api = "http://127.0.0.1:18441";
if (!js.includes(api))
  throw Error("Build frontend with VITE_API=http://127.0.0.1:18441 first");
const staticServer = http.createServer((req, res) => {
  if (!/^\/(?:assets\/[A-Za-z0-9_.-]+)?$/.test(req.url)) {
    res.writeHead(404);
    return res.end();
  }
  const file = dir + (req.url === "/" ? "/index.html" : req.url);
  res.setHeader(
    "Content-Type",
    {
      ".html": "text/html",
      ".js": "application/javascript",
      ".css": "text/css",
      ".wasm": "application/wasm",
    }[path.extname(file)] || "application/octet-stream",
  );
  fs.createReadStream(file)
    .on("error", () => {
      res.writeHead(404);
      res.end();
    })
    .pipe(res);
});
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const jar =
  process.env.SPRING_JAR ||
  path.resolve(__dirname, "../../../backend/target/app.jar");
(async () => {
  let b,
    java,
    fail = 0;
  try {
    await new Promise((resolve, reject) =>
      staticServer
        .on("error", reject)
        .listen(Number(new URL(origin).port), "127.0.0.1", resolve),
    );
    const probe = http.createServer();
    await new Promise((resolve, reject) =>
      probe
        .on("error", reject)
        .listen(Number(new URL(api).port), "127.0.0.1", resolve),
    );
    await new Promise((resolve) => probe.close(resolve));
    java = spawn(
      "java",
      [
        "-Xmx192m",
        "-XX:ActiveProcessorCount=2",
        "-jar",
        jar,
        "--spring.profiles.active=memory",
        "--server.address=127.0.0.1",
        "--server.port=" + new URL(api).port,
        "--FRONTEND_URL=" + origin,
      ],
      { stdio: ["ignore", "ignore", "inherit"] },
    );
    b = await chromium.launch({
      headless: true,
      executablePath: process.env.CHROMIUM_PATH,
    });
    for (let i = 0; i < 100; i++) {
      if (java.exitCode != null || i === 99) throw Error("Spring failed");
      if ((await fetch(api + "/inventory/seller/1").catch(() => null))?.ok)
        break;
      await pause(200);
    }
    async function test(label, action, width = 1366) {
      if (process.env.ONLY && !label.includes(process.env.ONLY)) return;
      const p = await b.newPage({ viewport: { width, height: 860 } }),
        reqs = [],
        issues = [];
      p.setDefaultTimeout(4500);
      await p.route("**/*", (r) =>
        [origin, api].includes(new URL(r.request().url()).origin)
          ? r.continue()
          : r.abort(),
      );
      if (process.env.DEBUG_TEST) {
        p.on("request", (r) => console.log(">>>", r.url()));
        p.on("requestfailed", (r) => console.log("XXX", r.url(), r.failure()));
        p.on("response", (r) => console.log("<<<", r.url(), r.status()));
        p.on("console", (m) => console.log("log", m.text()));
      }
      p.on("pageerror", (e) => issues.push(e.message));
      p.on("request", (r) => {
        if (r.url().startsWith(api))
          reqs.push(r.method() + " " + r.url().slice(api.length));
      });
      const btn = (name, el = p) =>
        el.getByRole("button", { name, exact: typeof name === "string" });
      const click = (name, el = p) => btn(name, el).first().click();
      const field = (id) => p.locator("#" + id);
      const row = (part) => p.getByRole("row").filter({ hasText: part });
      const go = (hash) => p.goto(origin + "/#" + hash);
      const wait = () =>
        p.evaluate(
          () =>
            new Promise((resolve) =>
              requestAnimationFrame(() =>
                requestAnimationFrame(() =>
                  requestAnimationFrame(() => resolve()),
                ),
              ),
            ),
        );
      const check = (cond, msg) => {
        if (!cond) issues.push(msg);
      };
      const hold = async (url, fail = false) => {
        let release, held, done;
        const gate = new Promise((res) => (release = res)),
          arrived = new Promise((res) => (held = res)),
          finished = new Promise((res) => (done = res));
        let used = false;
        await p.route(api + url, async (route) => {
          if (used) return route.fallback();
          used = true;
          try {
            const response = fail ? null : await route.fetch();
            held();
            await gate;
            if (fail) await route.abort("failed");
            else await route.fulfill({ response });
          } catch (e) {
            console.log("hold failed", e.message);
          } finally {
            done();
          }
        });
        return {
          arrived,
          release: async () => {
            release();
            await finished;
            await pause(80);
            await wait();
          },
        };
      };
      try {
        await Promise.race([
          action({
            p,
            api,
            go,
            row,
            btn,
            click,
            field,
            check,
            reqs,
            wait,
            hold,
            pause,
          }),
          new Promise((_, reject) =>
            setTimeout(() => reject(Error("timeout")), 20000).unref(),
          ),
        ]);
      } catch (e) {
        issues.push(e.message.slice(0, 280));
      }
      console.log(
        issues.length ? "FAIL" : "PASS",
        label,
        issues.join(", "),
        reqs.length,
        reqs.map((s) => s.replace("GET /inventory/seller/", "s")).join(" "),
      );
      if (issues.length) fail++;
      await p.close();
    }
    await require("./" + task + ".cjs")(test);
    if (fail) process.exitCode = 1;
  } finally {
    java?.kill();
    if (b) await b.close();
    staticServer.close();
  }
})();
