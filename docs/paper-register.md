# Paper Register OCR

This browser feature is available in the [submitted demo](../README.md). Buyer label scanning under **Part & Alternative Search** reads a single identifier for review. It does not create inventory. Neither scan requires the MiniLM service.

Open **Supplier Inventory Workspace → Bulk Inventory Import → Paper Register OCR**. Choose a JPG, PNG or WebP file of up to 10 MB. Rotate in quarter turns, then drag over the table to crop. Include the headings. Use one table per scan. The browser needs localhost or HTTPS for image hashing and network access for the first model load.

1. Select **Read register**. Compare the image with the editable table. Scores are PaddleOCR recognition scores for text regions. They do not measure whether a value landed in the correct column.
2. Check the mapping. Part Number and Quantity are mandatory. Map an unfamiliar heading manually, ignore it or keep it as an extra specification. A Specifications cell accepts a flat JSON object or pairs such as `bore:25 mm; seal:rubber`. Duplicate specification names need correction.
3. Edit cells as needed. Amber warnings flag low or missing confidence, multi-region cells and common look-alikes. A missing quantity stays blank. Correct or exclude it. No rows start selected. Check each reviewed row. Editing clears that row's selection and remapping clears all selections.
4. Select **Preview import**. The server validates the reviewed values. Check duplicate parts, existing stock, inactive records, category errors and the projected changes. Use the normal confirmation controls to apply the batch or cancel to leave stock unchanged.
5. Open **Import History → View Details → Register source** for the original readings, corrections and confidence. The source line number counts detected text lines, including the heading. Blank paper lines do not count.

## Data flow and limits

The existing lazy PaddleOCR JS 0.4.2 engine provides `poly`, text and confidence per detected region. This is not a table model. The adapter estimates skew from polygon edges, groups regions using median text height and aligns them to header or repeated column positions. Each detected line is a candidate row. Word wrapping, handwriting, stamps, merged cells, perspective distortion and large gaps can produce missing or incorrectly joined values. Crop and rescan or use manual inventory entry when the structure is wrong. Read at most 500 lines and 30 columns at once.

The image stays in browser memory. A preview creates a UTF-8 CSV named `register-<source>.csv` containing the checked rows and an unmapped OCR Evidence column. The existing multipart endpoint stores the original filename, image SHA-256, engine, rotation, crop, processed dimensions, cell polygons, scores and corrected values inside the raw row data. Polygon coordinates refer to the processed image. Evidence is client-supplied context, not an authenticated proof. Batch ownership, timestamp, server-side file hash and row outcomes use existing records. The batch hash covers the generated CSV, so changes to the review may change it. The normal 5 MB import limit applies.

No additional database schema, model service or credentials are required. The existing import service owns validation, conflict handling and transactional confirmation. A new preview replaces the in-browser review. The saved batch can be inspected later, but the source image and unchecked rows are unavailable after leaving the scan.

## Regression checks

From the repository root run `node --test frontend/tests/ocrPhase4.test.js frontend/tests/registerTable.test.js`. With Vite at localhost:5173, `node frontend/tests/browser/registerMetrics.cjs` runs the real engine on eight synthetic images without saving records. The script font is only a simulation.

For the full browser workflow, install Playwright Core and set CHROMIUM_PATH and NODE_PATH as in the [browser test guide](../frontend/tests/browser/README.md). Build the Spring Boot jar and set SPRING_JAR to its absolute path. Set the three Spring datasource variables to a fresh disposable database with URL `jdbc:postgresql://127.0.0.1:<port>/ocr_test_<unique lowercase letters and digits>`. Leave ports 18440 and 18441 free. Set TEST_XLSX to a one-row valid stock workbook to include the optional Excel preview and cancellation check.

```powershell
$env:TEST_DIST = Join-Path $env:TEMP ("register-ui-" + [guid]::NewGuid())
$env:VITE_API = "http://127.0.0.1:18441"
npm.cmd --prefix frontend run build -- --outDir "$env:TEST_DIST"
node frontend/tests/browser/register.cjs
```

The test starts Vite preview and a temporary Spring Boot process, creates two suppliers, commits a reviewed row, restarts Spring Boot and verifies history and access boundaries. It creates persistent test data in the disposable database. Never run it against a shared database.
