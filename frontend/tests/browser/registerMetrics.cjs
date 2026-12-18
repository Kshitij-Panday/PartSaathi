// Read-only evaluation against the local Vite dev server. All images are synthetic.
const { chromium } = require("playwright-core");

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH, headless: true });
  try {
    const p = await browser.newPage();
    await p.goto("http://localhost:5173");
    const results = await p.evaluate(async () => {
      const { initializeOcrEngine } = await import("/src/services/ocrService.js");
      const { extractTable, reviewRows } = await import("/src/services/registerTable.js");
      const { instance, initMs } = await initializeOcrEngine();
      const rows = [["Part No","Make","Qty","Rate"],["6205-2RS","SKF","12","245"],["6206-ZZ","NTN","7","350"]];
      const records = [];
      for (const variant of ["clean","skew","low light","script font","reordered","missing quantity","duplicate","extra specification"]) {
        const input = rows.map(row => [...row]);
        const expected = rows.slice(1).map(row=>[...row]);
        if (variant === "missing quantity") input[1][2] = expected[0][2] = "";
        if (variant === "duplicate") input[2][0] = expected[1][0] = input[1][0];
        if (variant === "extra specification") input.forEach((row,i)=>row.push(["Bore","25 mm","30 mm"][i]));
        if (variant === "reordered") input.forEach(row=>row.reverse());

        const canvas = document.createElement("canvas");
        canvas.width = 1120; canvas.height = 380;
        const ctx = canvas.getContext("2d");
        const gradient = ctx.createLinearGradient(0,0,1000,350);
        gradient.addColorStop(0,"#57534c"); gradient.addColorStop(1,"#d0cbc3");
        ctx.fillStyle = variant === "low light" ? gradient : "#fff";
        ctx.fillRect(0,0,1120,380);
        if (variant === "skew") ctx.rotate(0.045);
        ctx.font = variant === "script font" ? '32px "Segoe Script", cursive' : "32px Arial";
        ctx.fillStyle = "#111";
        input.forEach((row,i)=>row.forEach((text,j)=>
          ctx.fillText(text,50+j*(row.length===5 ? 212 : 265),75+i*105)));
        const file = await new Promise(resolve => canvas.toBlob(resolve));
        const start = performance.now();
        const [page] = await instance.predict(file);
        const metrics = { variant, ms: Math.round(performance.now() - start) };
        try {
          const table = extractTable(page.items);
          const actual = reviewRows(table);
          const counts = (field,index) => expected.filter((row,i)=>actual[i]?.values[field]===row[index]).length;
          const targets = ["partNumber","manufacturer","quantity","price"];
          if (variant === "reordered") targets.reverse();
          if (variant === "extra specification") targets.push("extra");
          records.push({...metrics, rows:actual.length, parts:counts("partNumber",0), qty:counts("quantity",2),
            mapping:targets.filter((key,i)=>table.columns[i]?.field===key).length,
            expectedColumns:targets.length,
            exactRows:expected.filter((row,i)=>["partNumber","manufacturer","quantity","price"]
              .every((field,j)=>actual[i]?.values[field]===row[j])).length,
            flagged:actual.filter(r=>r.uncertain||r.errors.length||r.duplicate).length});
        } catch (err) {
          records.push({...metrics, error:err.message});
        }
      }
      return { initMs, records };
    });
    console.log("Model initialization (ms)",results.initMs);
    console.table(results.records);
  } finally {
    await browser.close();
  }
})().catch(e=>{console.error(e); process.exitCode=1;});
