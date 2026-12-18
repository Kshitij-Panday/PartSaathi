import { test } from "node:test";
import assert from "node:assert/strict";
import { extractPartCandidates } from "../src/services/partCandidateExtractor.js";

test("preserve complete hyphenated identifiers from labels", () => {
  const result = extractPartCandidates("Siemens ATG-SMOKE-08EA4BB0-001 and A-1234567890-42");
  assert.deepEqual(result.candidates, ["ATG-SMOKE-08EA4BB0-001", "A-1234567890-42"]);
  assert.deepEqual(extractPartCandidates("sealed bearing for motor").candidates, []);
});
