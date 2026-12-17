/**
 * Neutralizes spreadsheet formula injection (=, +, -, @, tab, CR) and quotes CSV cells safely.
 */
export function escapeCsvCell(value) {
  if (value === null || value === undefined) {
    return "";
  }
  let text = String(value);
  if (/^[\s]*[=+\-@\t\r]/.test(text) || /^[=+\-@\t\r]/.test(text)) {
    text = `'${text}`;
  }
  if (/[",\r\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`;
  }
  return text;
}

export function buildCsvDocument(headers, rows) {
  const lines = [headers.map(escapeCsvCell).join(",")];
  for (const row of rows) {
    lines.push(row.map(escapeCsvCell).join(","));
  }
  return lines.join("\r\n");
}

export function triggerCsvDownload(filename, csvContent) {
  const blob = new Blob(["\uFEFF", csvContent], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}

export function downloadSampleInventoryTemplate() {
  const headers = [
    "Part Number",
    "Description",
    "Manufacturer",
    "Category",
    "Quantity",
    "Price",
    "bore",
    "outerDiameter",
    "width",
    "closure",
  ];
  const rows = [
    ["6205-2RS", "Deep groove ball bearing 25x52x15", "SKF", "BEARING", "12", "450", "25mm", "52mm", "15mm", "2RS"],
    ["B-42 BELT", "Classical V-belt B-42", "Fenner", "BELT", "8", "320", "", "", "", ""],
    ["E2B-M12KS04-M1-B1", "Inductive proximity sensor M12 PNP", "Omron", "SENSOR", "5", "1150", "", "", "", ""],
  ];
  triggerCsvDownload("partsaathi_inventory_template.csv", buildCsvDocument(headers, rows));
}

export function downloadImportRowReport(batch) {
  if (!batch) return;
  const rows = (batch.rows || []).map((row) => [
    row.rowNumber,
    row.rawPartNumber || "",
    row.normalizedPartNumber || "",
    row.manufacturer || "",
    row.description || "",
    row.category || "",
    row.quantity ?? "",
    row.price ?? "",
    row.previewStatus || "",
    row.resolutionStatus || "",
    row.existingItem ? row.existingItem.quantity : "",
    row.existingItem && row.existingItem.price != null ? row.existingItem.price : "",
    row.errorMessage || "",
  ]);
  const headers = [
    "Row Number",
    "Original Part Number",
    "Normalized Part Number",
    "Manufacturer",
    "Description",
    "Category",
    "Incoming Quantity",
    "Incoming Price",
    "Preview Status",
    "Resolution Status",
    "Existing Quantity",
    "Existing Price",
    "Validation / Conflict Note",
  ];
  triggerCsvDownload(
    `import_batch_${batch.batchId}_report.csv`,
    buildCsvDocument(headers, rows)
  );
}
