// PaddleOCR 0.4.2 reports a quadrilateral for each recognized text region.
// A region can include several words. Never split cell content at spaces.
export const fields = {
  partNumber: "Part Number", quantity: "Quantity", description: "Description",
  manufacturer: "Manufacturer", category: "Category", price: "Price",
  specifications: "Specifications",
};
const aliases = {
  partNumber: ["partno", "partnumber", "itemcode", "itemno", "pn", "stockcode", "materialcode", "sku", "partcode"],
  description: ["description", "itemdescription", "partname", "materialname", "itemname", "particulars"],
  manufacturer: ["manufacturer", "make", "brand", "mfr", "oem"],
  quantity: ["qty", "quantity", "stock", "balance", "closingstock", "availablestock", "availableqty"],
  price: ["price", "unitprice", "rate", "cost", "unitcost", "mrp"],
  category: ["category", "type", "partcategory"],
  specifications: ["specifications", "specification", "specs", "attributes"],
};

export function heading(value) {
  const key = value.toLowerCase().replace(/[^a-z0-9]/g, "");
  return Object.keys(aliases).find(field => aliases[field].includes(key));
}

function median(numbers) {
  const sorted = [...numbers].sort((a, b) => a - b);
  return sorted[Math.floor(sorted.length / 2)] ?? 0;
}

function region(item) {
  const { text, score, poly } = item;
  if (!text?.trim()) return null;
  if (!Array.isArray(poly) || poly.length < 4 ||
      !poly.every(p => Array.isArray(p) && p.length === 2 && p.every(Number.isFinite))) {
    throw Error("The OCR engine did not return usable positions. Try a clearer image.");
  }
  const xs = poly.map(p => p[0]), ys = poly.map(p => p[1]);
  const left = Math.min(...xs), right = Math.max(...xs);
  const slope = (poly[1][1] - poly[0][1]) / (poly[1][0] - poly[0][0]);
  return { left, right, x: (left + right) / 2, y: (Math.min(...ys) + Math.max(...ys)) / 2,
    h: Math.max(1, Math.max(...ys) - Math.min(...ys)), slope, text: text.trim(),
    score: Number.isFinite(score) && score >= 0 && score <= 1 ? score : null, poly };
}

function groupLines(tokens, height) {
  const slope = median(tokens.map(t => t.slope).filter(s => Math.abs(s) < 0.25));
  for (const token of tokens) token.baseline = token.y - token.x * slope;
  const lines = [];
  for (const token of tokens.sort((a, b) => a.baseline - b.baseline)) {
    const last = lines.at(-1);
    if (!last || token.baseline - median(last.map(t => t.baseline)) > height * 0.6) {
      lines.push([token]);
    } else last.push(token);
  }
  return lines.map(line => line.sort((a, b) => a.left - b.left));
}

// Combine adjacent header fragments only when they form a known field.
function headerCells(line, height) {
  const cells = [];
  for (let i = 0; i < line.length; i++) {
    const first = line[i], next = line[i + 1];
    const combined = next && first.text + " " + next.text;
    if (next && next.left - first.right < height && heading(combined)) {
      cells.push({ ...first, text: combined, right: next.right, x: (first.left + next.right) / 2 });
      i++;
    } else cells.push(first);
  }
  return cells;
}

function repeatedAnchors(lines, height) {
  const groups = [];
  for (const token of lines.flat().sort((a, b) => a.left - b.left)) {
    const last = groups.at(-1);
    if (!last || token.left - last[0].left > height * 1.25) groups.push([token]);
    else last.push(token);
  }
  const repeated = groups.filter(group => group.length > 1);
  const anchors = repeated.length >= 2 ? repeated.map(group => group[0])
    : lines.reduce((best, line) => line.length > best.length ? line : best, []);
  return anchors.map((token, i) => ({ ...token, text: "Column " + (i + 1) }));
}

export function extractTable(items) {
  const tokens = items.map(region).filter(Boolean);
  const height = median(tokens.map(t => t.h));
  const lines = groupLines(tokens, height);
  const candidates = lines.slice(0, 6).map(line => headerCells(line, height));
  const scores = candidates.map(line => new Set(line.map(t => heading(t.text)).filter(Boolean)).size);
  const best = Math.max(...scores);
  const index = best >= 2 ? scores.indexOf(best) : -1;
  const anchors = index < 0 ? repeatedAnchors(lines, height) : candidates[index];
  if (anchors.length < 2 || lines.length <= index + 1) {
    throw Error("No table found. Crop to a header and at least one row with separate cells.");
  }
  if (anchors.length > 30 || lines.length > 501) throw Error("Crop to 30 columns and 500 rows or fewer.");
  const columns = anchors.map(a => ({ name: a.text, field: heading(a.text) || "extra" }));
  const rows = lines.slice(index + 1).map((line, rowIndex) => {
    const groups = anchors.map(() => []);
    for (const token of line) {
      // Score left, centre and right alignment. A blank cell must not shift later values.
      const distances = anchors.map(a => Math.min(Math.abs(a.left - token.left),
        Math.abs(a.x - token.x), Math.abs(a.right - token.right)) + 0.15 * Math.abs(a.x - token.x));
      groups[distances.indexOf(Math.min(...distances))].push(token);
    }
    const cells = groups.map(group => {
      const original = group.map(t => t.text).join(" ");
      const score = group.length && group.every(t => t.score !== null)
        ? Math.min(...group.map(t => t.score)) : null;
      return { original, value: original, score, boxes: group.map(t => t.poly) };
    });
    return { cells, line: index + rowIndex + 2, selected: false };
  });
  return { columns, rows, headerLine: index + 1 };
}

export function mappingIssue(columns) {
  const assigned = columns.filter(c => c.field !== "ignore").map(c =>
    c.field === "extra" ? "extra:" + c.name.trim().toLowerCase() : c.field);
  if (new Set(assigned).size !== assigned.length) return "Each destination or extra specification must be unique.";
  if (!assigned.includes("partNumber") || !assigned.includes("quantity")) return "Map Part Number and Quantity.";
  return "";
}

export function needsReview(cell, field) {
  return cell.value === cell.original && !!cell.value &&
    (cell.score === null || cell.score < 0.9 || cell.boxes.length !== 1 ||
     (field === "partNumber" && /[0O]|[83]|2RS|ZZ/i.test(cell.value)) ||
     (["quantity", "price"].includes(field) && /[83]|^0\d/.test(cell.value)));
}

function parseSpecs(value) {
  if (!value) return {};
  if (value.startsWith("{")) {
    const obj = JSON.parse(value);
    if (obj && !Array.isArray(obj) && Object.values(obj).every(x => ["number","string"].includes(typeof x))) return obj;
    throw Error();
  }
  const specs = Object.create(null);
  for (const pair of value.split(/[;|]/)) {
    const match = pair.match(/^\s*([^:=]+?)\s*[:=]\s*(.+)$/);
    if (!match || !match[2].trim() || Object.hasOwn(specs, match[1])) throw Error();
    specs[match[1]] = match[2].trim();
  }
  return specs;
}

export function reviewRows({ columns, rows }) {
  const seen = new Set();
  return rows.map(row => {
    const values = {}, errors = [], extras = [];
    let uncertain = false;
    columns.forEach(({ field, name }, i) => {
      const cell = row.cells[i], value = cell.value.trim();
      if (field === "ignore") return;
      if (field === "extra") {
        if (value) extras.push([name.trim(), value]);
      } else values[field] = value;
      if (needsReview(cell, field)) uncertain = true;
    });
    const part = values.partNumber?.toUpperCase();
    if (!part || part.length > 80) errors.push("Check part number");
    if (!/^\d+$/.test(values.quantity ?? "") || Number(values.quantity) > 2147483647) errors.push("Check quantity");
    if (values.price && (!/^\d+(\.\d+)?$/.test(values.price) || !Number.isFinite(+values.price))) errors.push("Check price");
    try {
      const specs = Object.assign(Object.create(null), parseSpecs(values.specifications));
      for (const [name, value] of extras) {
        if (!name || Object.hasOwn(specs, name)) throw Error();
        specs[name] = value;
      }
      values.specifications = Object.keys(specs).length ? JSON.stringify(specs) : "";
    } catch { errors.push("Check specifications (key:value)"); }
    const duplicate = part && seen.has(part);
    if (part) seen.add(part);
    return { ...row, values, errors, duplicate, uncertain };
  });
}

// Keep evidence as an unmapped raw column on the existing supplier-owned batch.
// The CSV parser stores these cells separately from the inventory specification map.
export function reviewedCsv(table, source) {
  const rows = reviewRows(table).filter(row => row.selected);
  if (mappingIssue(table.columns) || !rows.length || rows.some(row => row.errors.length)) {
    throw Error("Choose valid rows after checking the column mapping.");
  }
  const csv = values => values.map(value => '"' + String(value ?? "").replaceAll('"', '""') + '"').join(",");
  return [csv([...Object.values(fields), "OCR Evidence"]), ...rows.map(row => {
    const evidence = { ...source, line: row.line, columns: table.columns,
      cells: row.cells.map(({ original, value, score, boxes }) => ({ original, value, score, boxes })) };
    return csv([...Object.keys(fields).map(key => row.values[key]), JSON.stringify(evidence)]);
  })].join("\r\n");
}
