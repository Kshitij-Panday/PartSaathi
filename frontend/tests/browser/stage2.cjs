module.exports = async (test) => {
  const inv = async (name, action, width) =>
    test(
      name,
      async (t) => {
        const { p, go, row, field } = t;
        await go("inventory");
        await row("6205-2RS").first().waitFor();
        const select = (id) =>
          field("demo-seller-select").selectOption(String(id), { force: true });
        const count = async () =>
          Number(
            await p
              .locator('[aria-label="Inventory summary metrics"] strong')
              .first()
              .innerText(),
          );
        await action({
          ...t,
          select,
          count,
          part: field("inv-part-number"),
          filter: p.getByRole("checkbox"),
        });
      },
      width,
    );
  await inv(
    "failed switch and retry",
    async ({ p, select, count, part, click, row, check, reqs, api }) => {
      await part.fill("ABANDON-DRAFT");
      await p.route(api + "/inventory/seller/2", (r) => r.abort(), {
        times: 1,
      });
      await select(2);
      await p.getByRole("alert").first().waitFor();
      check((await count()) === 0, "wrong metrics");
      check((await p.locator("tbody tr").count()) === 0, "old row");
      check((await part.inputValue()) === "", "old draft");
      await click("Refresh");
      await row("B-42 BELT").waitFor();
      check(
        (await count()) === 2 && (await p.getByRole("alert").count()) === 0,
        "retry failed",
      );
      check(reqs.length === 3, "excess requests");
    },
  );
  for (const fail of [false, true]) {
    await inv(
      "late " + (fail ? "failure" : "response") + " 1→2→1",
      async ({ p, select, hold, count, check, reqs, row }) => {
        const stale = await hold("/inventory/seller/2", fail);
        await select(2);
        await stale.arrived;
        await select(1);
        await row("6205-2RS").waitFor();
        await stale.release();
        check(
          (await count()) === 1 && !(await row("B-42 BELT").count()),
          "late rows",
        );
        check(!(await p.getByRole("alert").count()), "late error");
        check(reqs.length === 3, "extra GETs");
      },
    );
  }
  await inv(
    "late old refresh while new supplier pending",
    async ({ p, select, click, hold, btn, count, check, reqs, row }) => {
      const older = await hold("/inventory/seller/1");
      await click("Refresh");
      await older.arrived;
      const newer = await hold("/inventory/seller/2");
      await select(2);
      await newer.arrived;
      if (process.env.DEBUG_TEST)
        console.log(
          "before",
          await count(),
          await btn("Refresh").isDisabled(),
          await p.locator("tbody").allTextContents(),
        );
      await older.release();
      if (process.env.DEBUG_TEST)
        console.log(
          "after",
          await count(),
          await btn("Refresh").isDisabled(),
          await p.locator("tbody").allTextContents(),
        );
      check(await btn("Refresh").isDisabled(), "loading lost");
      check(
        (await count()) === 0 && !(await p.locator("tbody tr").count()),
        "old data while waiting",
      );
      await newer.release();
      await row("B-42 BELT").waitFor();
      check(reqs.length === 3, "extra GETs");
    },
  );
  await inv(
    "discard dialog and edit",
    async ({ p, row, click, check, select, part }) => {
      await click("Edit", row("6205-2RS"));
      await part.fill("DRAFT");
      await click("Deactivate", row("6205-2RS"));
      await p.getByRole("dialog").waitFor();
      await select(2);
      await row("B-42 BELT").waitFor();
      check(!(await p.getByRole("dialog").count()), "stale dialog");
      check((await part.inputValue()) === "", "stale edit");
    },
  );
  await inv(
    "filter stale response and retry",
    async ({ filter, p, check, hold, count, reqs, row }) => {
      const a = await hold("/inventory/seller/1?includeInactive=true", true);
      await filter.check();
      await a.arrived;
      await filter.uncheck();
      await row("6205-2RS").waitFor();
      await a.release();
      check(
        !(await p.getByRole("alert").count()) && (await count()) === 1,
        "stale filter error",
      );
      check(reqs.length === 3, "extra GETs");
    },
  );
  for (const fail of [true, false]) {
    await inv(
      "switch mid-write " + (fail ? "failure" : "success"),
      async ({
        select,
        hold,
        p,
        check,
        click,
        row,
        field,
        count,
        part,
        reqs,
      }) => {
        const stale = await hold("/inventory", fail);
        await part.fill("TEST-OLD");
        await field("inv-quantity").fill("7");
        await click("Add Inventory Item");
        await stale.arrived;
        await select(2);
        await row("B-42 BELT").waitFor();
        await part.fill("NEW-DRAFT");
        await stale.release();
        check(
          !(await p.locator(".alert-success,[role=alert]").count()),
          "stale message",
        );
        check((await part.inputValue()) === "NEW-DRAFT", "draft lost");
        check(
          (await row("B-42 BELT").count()) === 1 && (await count()) === 2,
          "stale write refresh",
        );
        check(reqs.length === 3, "old GET after write");
      },
    );
  }
  for (const width of [1366, 390]) {
    await inv(
      "CRUD/read targets and filter " + width,
      async ({ p, row, btn, click, check, field, part, reqs, filter }) => {
        const code = "CHECK-" + width;
        const submit = async (action, method) => {
          const [response] = await Promise.all([
            p.waitForResponse((r) => r.request().method() === method),
            action(),
          ]);
          const item = await response.json();
          check(
            response.ok() &&
              item.sellerId === 1 &&
              item.normalizedPartNumber === code,
            "incorrect write target or failure",
          );
          return item;
        };
        await part.fill(code);
        await field("inv-quantity").fill("3");
        const added = await submit(() => click("Add Inventory Item"), "POST");
        await click("Edit", row(code));
        await field("inv-quantity").fill("7");
        const updated = await submit(
          () => click("Save Inventory Changes"),
          "PATCH",
        );
        check(
          updated.id === added.id && updated.quantity === 7,
          "edit quantity",
        );
        await click("Deactivate", row(code));
        const deleted = await submit(
          () => click("Deactivate Item", p.getByRole("dialog")),
          "DELETE",
        );
        check(
          deleted.active === false && deleted.id === added.id,
          "deactivate",
        );
        await row(code).waitFor({ state: "detached" });
        await btn("Refresh").evaluate((el) =>
          el.disabled
            ? new Promise((r) => {
                const obs = new MutationObserver(() => {
                  if (!el.disabled) {
                    obs.disconnect();
                    r();
                  }
                });
                obs.observe(el, { attributes: true });
              })
            : null,
        );
        await filter.check();
        const restored = await submit(
          () => click("Reactivate", row(code)),
          "PATCH",
        );
        check(
          restored.active === true && restored.id === added.id,
          "reactivation",
        );
        await btn("Deactivate", row(code)).waitFor();
        check(reqs.length === 10, "CRUD HTTP count");
        console.log(
          "viewport",
          width,
          "scrollWidth",
          await p.evaluate(() => document.documentElement.scrollWidth),
        );
      },
      width,
    );
  }
};
