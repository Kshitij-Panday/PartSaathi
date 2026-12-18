import { useEffect, useRef, useState } from "react";
import Button from "../common/Button.jsx";
import { initializeOcrEngine, validateImageFile } from "../../services/ocrService.js";
import { extractTable, fields, mappingIssue, needsReview, reviewedCsv, reviewRows } from "../../services/registerTable.js";
import "./register.css";

function position(event) {
  const bounds = event.currentTarget.getBoundingClientRect();
  const fraction = n => Math.max(0, Math.min(1, n));
  return [fraction((event.clientX - bounds.left) / bounds.width),
    fraction((event.clientY - bounds.top) / bounds.height)];
}

function draw(image, rotation, crop) {
  const canvas = document.createElement("canvas");
  const scale = Math.min(1, 2400 / Math.max(image.width, image.height));
  const width = Math.round(image.width * scale), height = Math.round(image.height * scale);
  canvas.width = rotation % 180 ? height : width;
  canvas.height = rotation % 180 ? width : height;
  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "white";
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.translate(canvas.width / 2, canvas.height / 2);
  ctx.rotate(rotation * Math.PI / 180);
  ctx.drawImage(image, -width / 2, -height / 2, width, height);
  if (!crop) return canvas;
  const cut = document.createElement("canvas");
  cut.width = Math.round(canvas.width * crop.w);
  cut.height = Math.round(canvas.height * crop.h);
  cut.getContext("2d").drawImage(canvas, -crop.x * canvas.width, -crop.y * canvas.height);
  return cut;
}

function Review({ table, setTable, onPreview, busy }) {
  const rows = reviewRows(table);
  const issue = mappingIssue(table.columns);
  const count = rows.filter(row => row.selected).length;

  function mapColumn(i, field) {
    setTable({ ...table, columns: table.columns.map((col, j) => i === j ? { ...col, field } : col),
      rows: rows.map(row => ({ ...row, selected: false })) });
  }

  function update(index, change) {
    setTable({ ...table, rows: table.rows.map((row, i) => i === index ? { ...row, ...change } : row) });
  }

  return <fieldset className="register-review stack" disabled={busy}>
    <legend>Check the extracted rows</legend>
    <p className="field-hint">
      {table.headerLine ? "Detected headings on line " + table.headerLine + ". " : "No clear header. Map the columns manually. "}
      Compare each row with the image. Check amber cells for look-alike characters. Editing a row clears its selection.
    </p>
    {issue && <strong role="alert">{issue}</strong>}
    <div className="register-scroll">
      <table aria-label="Review extracted inventory">
        <thead><tr><th>Reviewed</th>{table.columns.map((column, i) =>
          <th key={i}><label>{column.name}
            <select className="select" aria-label={"Map " + column.name} value={column.field}
              onChange={e => mapColumn(i, e.target.value)}>
              {Object.entries(fields).map(([k,v]) => <option key={k} value={k}>{v}</option>)}
              <option value="extra">Extra specification</option><option value="ignore">Ignore</option>
            </select>
          </label></th>)}</tr></thead>
        <tbody>{rows.map((row, r) => <tr key={row.line}>
          <td>
            <label><input type="checkbox" aria-label={"Reviewed row " + (r + 1)}
              checked={row.selected} disabled={!!issue || !!row.errors.length}
              onChange={e => update(r, { selected: e.target.checked })} /> Row {r + 1}</label>
            <small>{row.errors.join(" · ") || (row.selected ? "Reviewed" : row.uncertain ? "Needs review" : "Check row")}</small>
            {row.duplicate && <small>Duplicate part</small>}
          </td>
          {row.cells.map((cell, c) => {
            const { field, name } = table.columns[c];
            const changed = cell.original !== cell.value;
            const uncertain = needsReview(cell, field);
            return <td key={c} className={uncertain ? "uncertain" : ""}>
              <input className="input" aria-label={name + " row " + (r + 1)} value={cell.value}
                disabled={field === "ignore"} onChange={e => update(r, { selected: false,
                  cells: row.cells.map((old, i) => i === c ? { ...old, value: e.target.value } : old) })}/>
              <small>{changed ? "Edited · " + (cell.original || "blank") :
                !cell.original ? "Blank" : (uncertain ? "Check · " : "") +
                (cell.score == null ? "Unknown confidence" : Math.round(cell.score * 100) + "%")}</small>
            </td>;
          })}
        </tr>)}</tbody>
      </table>
    </div>
    <div className="row-between">
      <span className="field-hint">Only checked rows enter preview. Confirm separately to change stock.</span>
      <Button disabled={!count || !!issue} onClick={onPreview}>Preview import ({count})</Button>
    </div>
  </fieldset>;
}

export default function PaperRegisterOcrSection({ onPreview, uploading }) {
  const [image, setImage] = useState(null);
  const [rotation, setRotation] = useState(0);
  const [crop, setCrop] = useState(null);
  const [result, setResult] = useState(null);
  const [progress, setProgress] = useState("");
  const [error, setError] = useState("");
  const preview = useRef(null);
  const start = useRef(null);
  const busy = !!progress || uploading;

  useEffect(() => () => image?.bitmap.close(), [image]);
  useEffect(() => {
    if (!image) return;
    const canvas = draw(image.bitmap, rotation);
    preview.current.width = canvas.width;
    preview.current.height = canvas.height;
    preview.current.getContext("2d").drawImage(canvas, 0, 0);
  }, [image, rotation]);

  async function choose(file) {
    if (!file) return;
    setError(""); setResult(null); setCrop(null); setRotation(0); setImage(null);
    const check = validateImageFile(file);
    if (!check.valid) return setError(check.error);
    setProgress("Preparing image…");
    try {
      const digest = await crypto.subtle.digest("SHA-256", await file.arrayBuffer());
      const hash = Array.from(new Uint8Array(digest), n => n.toString(16).padStart(2, "0")).join("");
      const bitmap = await createImageBitmap(file);
      setImage({ bitmap, name: file.name, hash });
    } catch {
      setError("Cannot open this image. Use a JPG, PNG or WebP on localhost or HTTPS.");
    } finally { setProgress(""); }
  }

  function drag(event) {
    if (!start.current) return;
    const [x, y] = position(event), [a, b] = start.current;
    setCrop({ x: Math.min(x, a), y: Math.min(y, b), w: Math.abs(a - x), h: Math.abs(b - y) });
  }

  async function scan() {
    setError(""); setProgress("Loading PaddleOCR…");
    try {
      const canvas = draw(image.bitmap, rotation, crop);
      if (Math.min(canvas.width, canvas.height) < 40) throw Error("Select a larger crop.");
      const { instance } = await initializeOcrEngine();
      setProgress("Reading table…");
      const blob = await new Promise(resolve => canvas.toBlob(resolve));
      const before = performance.now();
      const [page] = await instance.predict(blob);
      const table = extractTable(page?.items || []);
      setResult({ table, ms: Math.round(performance.now() - before),
        source: { name: image.name, sha256: image.hash, engine: "PaddleOCR JS 0.4.2 / PP-OCRv5",
          width: canvas.width, height: canvas.height, rotation, crop } });
    } catch (err) {
      setError(err.message || "Recognition failed. Check the connection or try a clearer image.");
    } finally { setProgress(""); }
  }

  function stage() {
    const csv = reviewedCsv(result.table, result.source);
    const name = image.name.replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 100);
    onPreview(new File([csv], "register-" + name + ".csv", { type: "text/csv" }));
  }

  return <div className="register stack">
    <p className="field-hint">Choose a JPG, PNG or WebP up to 10 MB. The image stays on this device.
      Preview saves the selected rows, original readings and source details to your import history.</p>
    <input type="file" aria-label="Register image" accept="image/jpeg,image/png,image/webp"
      disabled={busy || !!result} onChange={e => { choose(e.target.files[0]); e.target.value = ""; }}/>
    {image && <>
      <div className="register-image">
        <div>
          <canvas ref={preview} aria-label="Register preview" className={result ? "" : "crop-ready"}
            onPointerDown={e => {
              if (busy || result) return;
              e.currentTarget.setPointerCapture(e.pointerId);
              start.current = position(e);
            }}
            onPointerMove={drag} onPointerUp={() => { start.current = null; }}
            onPointerCancel={() => { start.current = null; }}/>
          {crop && <span style={{ left: crop.x * 100 + "%", top: crop.y * 100 + "%",
            width: crop.w * 100 + "%", height: crop.h * 100 + "%" }}/>}
        </div>
      </div>
      {!result ? <div className="row">
        <Button variant="secondary" disabled={busy} onClick={() => {
          setCrop(null); setRotation((rotation + 90) % 360);
        }}>Rotate 90°</Button>
        <Button variant="ghost" disabled={busy || !crop} onClick={() => setCrop(null)}>Clear crop</Button>
        <span className="field-hint">Drag across the table to crop. Include headings.</span>
        <Button disabled={busy} onClick={scan}>Read register</Button>
      </div> : <div className="row-between">
        <strong>{result.table.rows.length} rows · {(result.ms / 1000).toFixed(1)} s</strong>
        <Button variant="secondary" disabled={busy} onClick={() => setResult(null)}>Discard edits and rescan</Button>
      </div>}
    </>}
    {progress && <p role="status">{progress}</p>}
    {error && <p role="alert">{error}</p>}
    {result && <Review table={result.table} setTable={table => setResult({ ...result, table })}
      onPreview={stage} busy={busy}/>}
  </div>;
}
