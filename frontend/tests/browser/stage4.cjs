module.exports = async function stage4(test) {
  for (const width of [1366, 390]) {
    await test(
      "Search to SOS at " + width,
      async ({ go, field, p, click, check, api, reqs }) => {
        const part = "UNKNOWN-" + width + "-Z";
        await go("inventory-search");
        await field("inventory-search-part").fill("  " + part + "  ");
        await click(/Search Exact/);
        await click("Raise SOS for " + part);
        const box = field("sos-part-input");
        check((await box.inputValue()) === part, "Sample part replaced search");
        check(reqs.length === 2, "Unwanted prefill request");
        await box.fill(part + "-REV");
        const [response] = await Promise.all([
          p.waitForResponse((r) => r.url() === api + "/sos"),
          p.locator("form button[type=submit]").click(),
        ]);
        const data = await response.json();
        check(
          response.request().postDataJSON().text === part + "-REV",
          "Wrong payload",
        );
        check(data.part === part + "-REV", "Unexpected part in response");
        await p
          .getByRole("heading", {
            name: "SOS Request #" + data.id,
            exact: true,
          })
          .waitFor();
        check(
          reqs.filter((r) => r === "POST /sos").length === 1,
          "Duplicate submission",
        );
        await go("new-sos");
        check(
          !(await box.inputValue()).includes("UNKNOWN"),
          "Prefill leaked on new visit",
        );
      },
      width,
    );
  }
  await test("Untouched search creates the requested part", async ({
    p,
    go,
    field,
    api,
    click,
    check,
  }) => {
    await go("inventory-search");
    await field("inventory-search-part").fill("PN-ALPHA-Z");
    await click(/Search Exact/);
    await click("Raise SOS for PN-ALPHA-Z");
    const [r] = await Promise.all([
      p.waitForResponse((r) => r.url() === api + "/sos"),
      p.locator("form button[type=submit]").click(),
    ]);
    check(
      r.request().postDataJSON().text === "PN-ALPHA-Z" &&
        (await r.json()).part === "PN-ALPHA-Z",
      "Wrong part sent",
    );
  });
  await test("Unsubmitted text does not change a completed search", async ({
    go,
    p,
    field,
    click,
    check,
    btn,
  }) => {
    await go("inventory-search");
    await field("inventory-search-part").fill("OLD-PART");
    await click(/Search Exact/);
    await btn("Raise SOS for OLD-PART").waitFor();
    await field("inventory-search-part").fill("NEW-PART");
    check(
      !(await btn("Raise SOS for NEW-PART").count()),
      "Unsearched item attached to old result",
    );
  });
};
