// Seed other requests directly so the observed browser traffic belongs to the UI.
module.exports = async function stage3(test) {
  const bearing = "6205-2RS",
    belt = "B-42 BELT";
  const path = (id) => `/sos/${id}/alternatives`;
  const scenario = (label, run) =>
    test(label, async (t) => {
      const { p, api, check, click, btn, reqs, go, field, wait } = t;
      const review = btn("Approve Alternative");
      const heading = (id) =>
        p.getByRole("heading", { name: `SOS Request #${id}`, exact: true });
      const reads = (id) => reqs.filter((r) => r === "GET " + path(id)).length;
      const seed = async (text) => {
        const res = await p.request.post(api + "/sos", { data: { text } });
        if (!res.ok()) throw Error("Failed to seed test SOS");
        return (await res.json()).id;
      };
      async function lookup(id) {
        await field("active-sos-lookup").fill(String(id));
        await click("Load Request");
        await heading(id).waitFor();
        await wait();
      }
      async function create(text) {
        await go("new-sos");
        await field("sos-part-input").fill(text);
        const [res] = await Promise.all([
          p.waitForResponse((r) => r.url() === api + "/sos"),
          p.locator("form button[type=submit]").first().click(),
        ]);
        const { id } = await res.json();
        await heading(id).waitFor();
        await wait();
        return id;
      }
      async function verifyBelt(id) {
        check(
          await heading(id).isVisible(),
          "Previous SOS replaced the latest selection",
        );
        const persisted = await p.evaluate(() =>
          sessionStorage.getItem("partsaathi_active_sos_id"),
        );
        check(persisted === String(id), "Session restored an old ID");
        check(
          !(await review.count()),
          "Another SOS's approval action is visible",
        );
        check(
          !(await p.getByText(/6205-2RS → 6205-ZZ/).count()),
          "Bearing alternative shown for a belt",
        );
      }
      await run({ ...t, reads, review, seed, create, lookup, verifyBelt });
    });

  await scenario(
    "Create, restore and refresh",
    async ({ create, review, p, check, click, reads, wait }) => {
      const id = await create(bearing);
      await review.waitFor();
      check(reads(id) === 1, "Expected one alternatives GET on create");
      await p.reload();
      await review.waitFor();
      await wait();
      check(reads(id) === 2, "Expected one more GET on restore");
      const refreshed = p.waitForResponse((r) => r.url().endsWith(path(id)));
      await click("Refresh Status");
      await refreshed;
      await wait();
      check(reads(id) === 3, "Expected one more GET on refresh");
    },
  );

  await scenario(
    "Unavailable alternatives after switch and retry",
    async ({
      create,
      seed,
      review,
      p,
      api,
      lookup,
      click,
      check,
      verifyBelt,
      wait,
      reads,
    }) => {
      const a = await create(bearing);
      await review.waitFor();
      const b = await seed(belt);
      const url = api + path(b);
      await p.route(url, (r) => r.abort("failed"));
      const failed = p.waitForEvent("requestfailed", (r) => r.url() === url);
      await lookup(b);
      await failed;
      await wait();
      await verifyBelt(b);
      check(
        !(await p.getByText("SOS Request #" + a, { exact: true }).count()),
        "Old created notice remained visible",
      );
      check(
        (await p.getByRole("alert").count()) > 0,
        "Missing alternatives error",
      );
      await p.unroute(url);
      const retryAction = p.getByRole("button", { name: "Retry Alternatives" });
      check(await retryAction.isVisible(), "No independent alternatives retry");
      const retry = p.waitForResponse(url);
      if (await retryAction.isVisible()) await retryAction.click();
      else await click("Refresh Status");
      await retry;
      await wait();
      check(!(await p.getByRole("alert").count()), "Retry did not clear error");
      check(reads(b) === 2, "Extra alternatives GETs after switch/retry");
    },
  );

  for (const fail of [false, true]) {
    await scenario(
      "Late alternatives " + (fail ? "failure" : "success"),
      async ({ seed, hold, lookup, go, verifyBelt, p, check, reads }) => {
        const a = await seed(bearing),
          b = await seed(belt);
        const old = await hold(path(a), fail);
        await go("active");
        await lookup(a);
        await old.arrived;
        await lookup(b);
        await old.release();
        await verifyBelt(b);
        check(
          reads(a) === 1 && reads(b) === 1,
          "Duplicate reads during switch",
        );
        check(
          !(await p.getByRole("alert").count()),
          "Late error for previous SOS",
        );
      },
    );
  }

  await scenario(
    "Poll returns after selection changes",
    async ({ seed, hold, lookup, go, check, verifyBelt, reqs }) => {
      const a = await seed(bearing),
        b = await seed(belt);
      await go("active");
      await lookup(a);
      const old = await hold("/sos/" + a);
      await old.arrived;
      await lookup(b);
      await old.release();
      await verifyBelt(b);
      check(
        reqs.filter((r) => r === "GET /sos/" + a).length === 2,
        "Expected initial read and one poll",
      );
    },
  );

  for (const mode of ["restore", "lookup"]) {
    await scenario(
      "New SOS during " + mode,
      async ({ seed, p, field, click, hold, go, create, verifyBelt }) => {
        const a =
          mode === "restore" ? await create(bearing) : await seed(bearing);
        const old = await hold("/sos/" + a);
        if (mode === "restore") {
          await go("new-sos");
          await p.reload();
        } else {
          await go("active");
          await field("active-sos-lookup").fill(String(a));
          await click("Load Request");
        }
        await old.arrived;
        const b = await create(belt);
        await old.release();
        await verifyBelt(b);
      },
    );
  }

  await scenario(
    "Selection changes during technician decision",
    async ({ seed, go, lookup, hold, p, api, review, verifyBelt, check }) => {
      const a = await seed(bearing),
        b = await seed(belt);
      const { matches } = await (await p.request.get(api + path(a))).json();
      const old = await hold(
        `/sos/${a}/matches/${matches[0].matchId}/decision`,
      );
      await go("active");
      await lookup(a);
      await review.click();
      await old.arrived;
      await lookup(b);
      await old.release();
      await verifyBelt(b);
      check(
        !(await p.getByText(/recorded for 6205-ZZ/).count()),
        "Stale decision feedback",
      );
    },
  );

  await scenario(
    "Approve and reject",
    async ({ create, click, review, p, wait, check, reads }) => {
      const id = await create(bearing);
      await review.waitFor();
      for (const [action, result] of [
        ["Approve Alternative", "Technician-Approved Potential Alternative"],
        ["Reject Alternative", "Technician Rejected"],
      ]) {
        const before = reads(id);
        await click(action);
        await p.getByText(result, { exact: true }).first().waitFor();
        await wait();
        check(
          reads(id) === before + 1,
          "Expected one alternatives GET for " + action,
        );
      }
    },
  );

  await scenario(
    "Seller reply, acceptance and closed restore",
    async ({
      create,
      go,
      p,
      field,
      click,
      check,
      wait,
      reads,
      pause,
      reqs,
    }) => {
      const id = await create(bearing);
      await go("seller-console");
      await field("console-seller-select").selectOption("1");
      await field("console-price-input").fill("459");
      await click("Send Yes Quote");
      await p
        .getByText(/Reply recorded/)
        .first()
        .waitFor();
      await go("active");
      await click("Accept Offer");
      const before = reads(id);
      await click("Accept Offer", p.getByRole("dialog"));
      await p
        .getByText(/Offer Accepted from/)
        .first()
        .waitFor();
      await wait();
      check(
        reads(id) === before + 1,
        "Expected one alternatives GET on acceptance",
      );
      await p.reload();
      await p
        .getByText(/Auto-polling stopped/)
        .first()
        .waitFor();
      await wait();
      check(
        reads(id) === before + 2,
        "Expected one more GET when restoring closed SOS",
      );
      // Observe a full three-second poll interval after a closed request reloads.
      const closedRequests = reqs.length;
      await pause(3300);
      check(reqs.length === closedRequests, "Closed request kept polling");
    },
  );
};
