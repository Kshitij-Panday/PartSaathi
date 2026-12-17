import assert from "node:assert/strict";
import test from "node:test";
import {
  buildConfirmedSosText,
  extractPartCandidates,
} from "../src/services/partCandidateExtractor.js";
import { MAX_IMAGE_BYTES, validateImageFile } from "../src/services/ocrService.js";

test("extractPartCandidates handles Siemens nameplate text without treating specs/ratings as parts", () => {
  const siemens = extractPartCandidates(
    "SIEMENS IECIEN60034 1AV2083C 1LE10010DC322AA4 IP55 FS80M WT13kg 230 0.55 935"
  );
  assert.equal(siemens.manufacturer, "SIEMENS");
  assert.deepEqual(siemens.candidates, ["1AV2083C", "1LE10010DC322AA4", "FS80M"]);

  const byValue = Object.fromEntries(siemens.candidateDetails.map((d) => [d.value, d]));
  assert.equal(byValue["1AV2083C"].label, "Model / identifier — verify");
  assert.equal(byValue["1LE10010DC322AA4"].label, "Model / identifier — verify");
  assert.equal(byValue["FS80M"].label, "Motor frame identifier — verify");
});

test("extractPartCandidates splits adjacent concatenated OCR tokens cleanly and excludes false positives", () => {
  const blob = extractPartCandidates(
    "SIEMENS D-90441 Nürnberg IECIEN6003490441 N1AV2083C1LE10010DC322AA4IP55FS80MWT13KG50501135 5050 1135 90441"
  );
  assert.equal(blob.manufacturer, "SIEMENS");
  assert.deepEqual(blob.candidates, ["1AV2083C", "1LE10010DC322AA4", "FS80M"]);
});

test("extractPartCandidates extracts bearings, belts, and linear identifiers", () => {
  assert.deepEqual(extractPartCandidates("need 6205-2RS and 6304-ZZ").candidates, [
    "6205-2RS",
    "6304-ZZ",
  ]);
  assert.deepEqual(extractPartCandidates("6203 c3").candidates, ["6203 C3"]);
  assert.deepEqual(extractPartCandidates("LM8UU UCP204 608ZZ B-42 BELT").candidates, [
    "LM8UU",
    "UCP204",
    "608ZZ",
    "B-42 BELT",
  ]);
});

test("extractPartCandidates ignores electrical specs, weights, dates, serials, qty, and price", () => {
  const specs = extractPartCandidates(
    "230V 400V 50Hz 10mm 0.55kW 13kg WT13kg IP55 IEC60034 1440RPM Date 2024-05-12 SN-987654 Serial: 12345 Qty 10 Price 4500"
  );
  assert.deepEqual(specs.candidates, []);
});

test("extractPartCandidates handles empty and ambiguous OCR results", () => {
  const empty = extractPartCandidates("");
  assert.deepEqual(empty.candidates, []);
  assert.equal(empty.primaryPart, "");

  const ambiguous = extractPartCandidates("   blurry motor plate 50Hz 230V   ");
  assert.deepEqual(ambiguous.candidates, []);
  assert.equal(ambiguous.primaryPart, "");
});

test("buildConfirmedSosText formats model vs part identifiers without claiming compatibility", () => {
  assert.equal(
    buildConfirmedSosText({
      manufacturer: "SIEMENS",
      selectedCandidate: "1AV2083C",
      candidateKind: "model-identifier",
      editedText: "SIEMENS 1AV2083C",
    }),
    "Need SIEMENS spare part (model/identifier: 1AV2083C, verify exact part)."
  );
  assert.equal(
    buildConfirmedSosText({
      manufacturer: "SKF",
      selectedCandidate: "6205-2RS",
      candidateKind: "part-code",
      editedText: "SKF 6205-2RS",
    }),
    "Need SKF spare part 6205-2RS urgently."
  );
});

test("validateImageFile accepts JPG, PNG, WebP under 10 MB and rejects invalid/oversized/empty", () => {
  assert.equal(validateImageFile({ name: "label.jpg", type: "image/jpeg", size: 1024 }).valid, true);
  assert.equal(validateImageFile({ name: "label.png", type: "image/png", size: 2048 }).valid, true);
  assert.equal(validateImageFile({ name: "label.webp", type: "image/webp", size: 2048 }).valid, true);

  assert.equal(validateImageFile({ name: "doc.pdf", type: "application/pdf", size: 1024 }).valid, false);
  assert.equal(validateImageFile({ name: "empty.png", type: "image/png", size: 0 }).valid, false);
  assert.equal(
    validateImageFile({ name: "huge.jpg", type: "image/jpeg", size: MAX_IMAGE_BYTES + 1 }).valid,
    false
  );
});
