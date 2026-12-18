const MANUFACTURER_ALIASES = {
  "SVENSKA KULLAGERFABRIKEN": "SKF",
  SKF: "SKF",
  "NIPPON SEIKO": "NSK",
  NSK: "NSK",
  "SCHAEFFLER FAG": "FAG",
  SCHAEFFLER: "FAG",
  FAG: "FAG",
  INA: "INA",
  NTN: "NTN",
  TIMKEN: "TIMKEN",
  JTEKT: "KOYO",
  KOYO: "KOYO",
  NACHI: "NACHI",
  NBC: "NBC",
  HIWIN: "HIWIN",
  THK: "THK",
  IKO: "IKO",
  MISUMI: "MISUMI",
  GATES: "GATES",
  "FENNER INDIA": "FENNER",
  FENNER: "FENNER",
  OPTIBELT: "OPTIBELT",
  CONTITECH: "CONTITECH",
  PIX: "PIX",
  SIEMENS: "SIEMENS",
  ABB: "ABB",
  OMRON: "OMRON",
  "SCHNEIDER ELECTRIC": "SCHNEIDER",
  SCHNEIDER: "SCHNEIDER",
  "BOSCH REXROTH": "BOSCH REXROTH",
  REXROTH: "BOSCH REXROTH",
  BOSCH: "BOSCH",
  FESTO: "FESTO",
  SMC: "SMC",
  "ALLEN-BRADLEY": "ALLEN-BRADLEY",
  "ALLEN BRADLEY": "ALLEN-BRADLEY",
};

const KNOWN_SUFFIXES = new Set([
  "C2", "C3", "C4", "C5", "CN",
  "P4", "P5", "P6",
  "2RS", "2RS1", "2RSH", "2RSR", "RS",
  "2Z", "ZZ", "2ZR", "Z",
  "OPEN", "NR", "N", "E", "ECP", "ECJ", "ECM", "EM", "ETN9", "TN9", "TVH",
  "W33", "K", "K30", "M", "MA", "MB", "HT", "VT", "UU", "LUU",
]);

const NON_PART_CONTEXT_WORDS = new Set([
  "QTY", "QUANTITY", "PCS", "PIECES", "PIECE", "NOS", "UNITS",
  "RS", "INR", "USD", "EUR", "PRICE", "COST", "BUDGET",
  "YEAR", "YR", "DATE", "MFG", "DOM",
  "SERIAL", "SR", "SN", "S/N",
  "PHONE", "MOBILE", "MOB", "TEL", "CALL", "CONTACT",
  "PIN", "ZIP", "POSTAL", "PLZ", "POST", "ADDRESS", "ADDR",
  "D", "DE",
  "ORDER", "INV", "INVOICE", "PO", "BILL", "REF",
  "BATCH", "LOT",
  "KM", "KMS", "HRS", "HR", "HOURS", "HOUR", "MINS", "MIN", "MINUTES", "SEC", "SECONDS",
  "DAY", "DAYS",
]);

const RECOGNIZED_BEARING_SERIES_PATTERN = /^(?:1[23]\d{2}|2[23]\d{2}|6[023489]\d{2}|7[23]\d{2}|30[23]\d{2}|32[023]\d{2}|51[12]\d{2}|52[23]\d{2}|22[23]\d{2}|23[012]\d{2})$/;
const POSTAL_FOLLOWING_CITY_PATTERN = /^\s*(?:NURNBERG|NÜRNBERG|ERLANGEN|MUNICH|MÜNCHEN|BERLIN|STUTTGART|GERMANY)\b/;

const UNIT_SUFFIXES = new Set([
  "MM", "CM", "M", "KM", "INCH", "IN",
  "KG", "G", "MG", "LB", "LBS",
  "V", "VAC", "VDC", "KV", "MV",
  "A", "MA", "AMP", "AMPS",
  "W", "KW", "MW", "HP",
  "HZ", "KHZ", "MHZ",
  "RPM", "BAR", "PSI", "KPA", "MPA",
  "L", "ML", "CC",
  "HR", "HRS", "MIN", "MINS", "SEC", "SECS",
]);

const MAX_SINGLE_CANDIDATE_LENGTH = 20;

const BELT_PATTERN = /\b([A-Z]{1,3})-?(\d{2,4})\s+(?:V-?)?BELT\b/g;
const HYPHENATED_OR_SLASHED_PATTERN = /\b(?=[A-Z0-9/-]*[A-Z])(?=[A-Z0-9/-]*\d)(?:[A-Z0-9]{2,}(?:[-/][A-Z0-9]+)+|[A-Z](?:[-/][A-Z0-9]+){2,})\b/g;
const ALPHANUMERIC_PATTERN = /\b(?=[A-Z0-9]*[A-Z])(?=[A-Z0-9]*\d)[A-Z0-9]{4,20}\b/g;
const SPACE_SUFFIX_PATTERN = /\b(\d{4,5})\s+([A-Z0-9]{1,5})\b/g;
const STANDALONE_SERIES_PATTERN = /\b(\d{4,5})\b/g;

const DATE_LIKE_PATTERN = /^\d{2,4}[-/]\d{1,2}(?:[-/]\d{2,4})?$/;
const SERIAL_LIKE_PREFIX_PATTERN = /^(?:SN|S\/N|SER)[-/]?\d+$/;
const STANDARD_OR_RATING_PATTERN = /^(?:IEC|IECIEN|IEC\/EN|EN\d{4,5}|ISO\d{4,5}|DIN\d{3,5}|IP\d{2}[A-Z]?|IC\d{3}|IM[A-Z]\d|CL[A-Z]?\d?|WT\d+(?:\.\d+)?[A-Z]*)/;
const FRAME_SIZE_PATTERN = /^FS\d{2,3}[A-Z]{0,2}$/;
const MODEL_IDENTIFIER_PATTERN = /^(?:1[A-Z]{2}\d{3,}[A-Z0-9]*|3R[A-Z]\d{4}[A-Z0-9-]*|[A-Z0-9]{8,20})$/;

export function normalizePartText(rawText) {
  if (typeof rawText !== "string") return "";
  return rawText.trim().replace(/\s+/g, " ").toUpperCase();
}

/**
 * Splits overly long concatenated OCR tokens (> 20 chars) at clear embedded nameplate
 * boundaries (e.g. IP55, WT13KG, FS80M, 1AV..., 1LE..., IEC...) without altering normal tokens.
 */
function segmentConcatenatedOcrText(normalized) {
  return normalized
    .split(" ")
    .map((token) => {
      if (token.length <= MAX_SINGLE_CANDIDATE_LENGTH || /^[A-Z0-9]+(?:[-/][A-Z0-9]+)+$/.test(token)) {
        return token;
      }
      return token
        .replace(/(IEC(?:IEN)?\d+)/g, " $1 ")
        .replace(/(IP\d{2})(?=[A-Z0-9])/g, " $1 ")
        .replace(/(WT\d+(?:\.\d+)?(?:KG|G|LBS?))/g, " $1 ")
        .replace(/(FS\d{2,3}[A-Z]{0,2})/g, " $1 ")
        .replace(/(1LE[0-9A-Z]{5,15})/g, " $1 ")
        .replace(/(1AV[0-9A-Z]{4,10})/g, " $1 ")
        .replace(/^[A-Z](?=(?:1AV|1LE)\d)/, "")
        .trim();
    })
    .join(" ")
    .replace(/\s+/g, " ")
    .trim();
}

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function extractManufacturers(normalized) {
  const hits = [];
  for (const [alias, canonical] of Object.entries(MANUFACTURER_ALIASES)) {
    const regex = new RegExp(`\\b${escapeRegExp(alias)}\\b`, "g");
    let match;
    while ((match = regex.exec(normalized)) !== null) {
      hits.push({ start: match.index, end: match.index + match[0].length, canonical });
    }
  }
  hits.sort((a, b) => a.start - b.start || b.end - a.end);

  const unique = [];
  const seen = new Set();
  let lastEnd = -1;
  for (const hit of hits) {
    if (hit.start >= lastEnd) {
      if (!seen.has(hit.canonical)) {
        seen.add(hit.canonical);
        unique.push(hit.canonical);
      }
      lastEnd = hit.end;
    }
  }
  return unique;
}

function isUnitOrSpecToken(token) {
  if (/^(?:WT|NET|GROSS)?\d+(?:\.\d+)?([A-Z]+)$/.test(token)) {
    const unitMatch = /([A-Z]+)$/.exec(token);
    if (unitMatch && UNIT_SUFFIXES.has(unitMatch[1])) {
      return true;
    }
  }
  return STANDARD_OR_RATING_PATTERN.test(token);
}

function isPrecededByDecimal(text, start) {
  return start >= 2 && text[start - 1] === "." && /\d/.test(text[start - 2]);
}

function isPrecededByNonPartContext(text, tokenStart) {
  const prefix = text.slice(0, tokenStart).trimEnd();
  if (!prefix) return false;

  if (prefix.endsWith("#") || prefix.endsWith(":")) {
    const beforePunct = prefix.slice(0, -1).trimEnd();
    const lastWord = beforePunct.split(" ").pop()?.replace(/[^A-Z0-9/]/g, "") ?? "";
    if (prefix.endsWith("#") || NON_PART_CONTEXT_WORDS.has(lastWord)) {
      return true;
    }
  }

  const lastWord = prefix.split(" ").pop()?.replace(/[^A-Z0-9/]/g, "") ?? "";
  return NON_PART_CONTEXT_WORDS.has(lastWord);
}

function isCoveredByExisting(start, end, matches) {
  return matches.some((m) => start >= m.start && end <= m.end);
}

function classifyCandidate(value, manufacturers) {
  if (FRAME_SIZE_PATTERN.test(value)) {
    return {
      value,
      kind: "frame-identifier",
      label: "Motor frame identifier — verify",
      requiresVerification: true,
    };
  }
  if (MODEL_IDENTIFIER_PATTERN.test(value) || manufacturers.includes("SIEMENS")) {
    if (!/^\d{4,5}(?:[- ][A-Z0-9]{1,5})?$/.test(value) && !/BELT$/.test(value) && !/^(?:LM|UC|SC|KP)\d/.test(value)) {
      return {
        value,
        kind: "model-identifier",
        label: "Model / identifier — verify",
        requiresVerification: true,
      };
    }
  }
  return {
    value,
    kind: "part-code",
    label: "Part identifier — verify",
    requiresVerification: true,
  };
}

export function extractPartCandidates(rawText) {
  const originalText = typeof rawText === "string" ? rawText : "";
  const normalizedText = normalizePartText(originalText);

  if (!normalizedText) {
    return {
      originalText,
      normalizedText: "",
      primaryPart: "",
      candidates: [],
      candidateDetails: [],
      manufacturer: null,
      manufacturers: [],
    };
  }

  const segmentedText = segmentConcatenatedOcrText(normalizedText);
  const manufacturers = extractManufacturers(segmentedText);
  const matches = [];

  for (const m of segmentedText.matchAll(BELT_PATTERN)) {
    matches.push({ start: m.index, end: m.index + m[0].length, value: `${m[1]}-${m[2]} BELT` });
  }

  for (const m of segmentedText.matchAll(HYPHENATED_OR_SLASHED_PATTERN)) {
    const token = m[0];
    if (
      token.length > 80 ||
      DATE_LIKE_PATTERN.test(token) ||
      SERIAL_LIKE_PREFIX_PATTERN.test(token) ||
      isUnitOrSpecToken(token)
    ) {
      continue;
    }
    if (!isCoveredByExisting(m.index, m.index + token.length, matches)) {
      matches.push({ start: m.index, end: m.index + token.length, value: token });
    }
  }

  for (const m of segmentedText.matchAll(SPACE_SUFFIX_PATTERN)) {
    const [, core, suffix] = m;
    if (
      KNOWN_SUFFIXES.has(suffix) &&
      !isPrecededByDecimal(segmentedText, m.index) &&
      !isPrecededByNonPartContext(segmentedText, m.index)
    ) {
      matches.push({ start: m.index, end: m.index + m[0].length, value: `${core} ${suffix}` });
    }
  }

  for (const m of segmentedText.matchAll(ALPHANUMERIC_PATTERN)) {
    const token = m[0];
    if (
      token.length > MAX_SINGLE_CANDIDATE_LENGTH ||
      /[-/]/.test(segmentedText[m.index - 1] || "") ||
      /[-/]/.test(segmentedText[m.index + token.length] || "") ||
      isUnitOrSpecToken(token) ||
      isPrecededByDecimal(segmentedText, m.index) ||
      isPrecededByNonPartContext(segmentedText, m.index)
    ) {
      continue;
    }
    if (!isCoveredByExisting(m.index, m.index + token.length, matches)) {
      matches.push({ start: m.index, end: m.index + token.length, value: token });
    }
  }

  for (const m of segmentedText.matchAll(STANDALONE_SERIES_PATTERN)) {
    const start = m.index;
    const end = start + m[0].length;
    const num = m[1];
    const prev = start > 0 ? segmentedText[start - 1] : " ";
    const next = end < segmentedText.length ? segmentedText[end] : " ";
    if (prev === "-" || prev === "/" || next === "-" || next === "/") continue;
    if (isPrecededByDecimal(segmentedText, start)) continue;
    if (isPrecededByNonPartContext(segmentedText, start)) continue;
    if (POSTAL_FOLLOWING_CITY_PATTERN.test(segmentedText.slice(end))) continue;
    if (!RECOGNIZED_BEARING_SERIES_PATTERN.test(num)) continue;
    if (!isCoveredByExisting(start, end, matches)) {
      matches.push({ start, end, value: num });
    }
  }

  matches.sort((a, b) => a.start - b.start || b.end - a.end);

  const candidates = [];
  const seen = new Set();
  let lastEnd = -1;
  for (const match of matches) {
    if (match.start >= lastEnd) {
      if (!seen.has(match.value)) {
        seen.add(match.value);
        candidates.push(match.value);
      }
      lastEnd = match.end;
    }
  }

  const candidateDetails = candidates.map((value) => classifyCandidate(value, manufacturers));

  return {
    originalText,
    normalizedText,
    primaryPart: candidates[0] ?? "",
    candidates,
    candidateDetails,
    manufacturer: manufacturers[0] ?? null,
    manufacturers,
  };
}

export function buildConfirmedSosText({ manufacturer, selectedCandidate, candidateKind, editedText }) {
  const part = typeof selectedCandidate === "string" ? selectedCandidate.trim() : "";
  const brand = typeof manufacturer === "string" ? manufacturer.trim() : "";
  const fallback = typeof editedText === "string" ? editedText.trim() : "";

  if (part && candidateKind === "model-identifier") {
    return brand
      ? `Need ${brand} spare part (model/identifier: ${part}, verify exact part).`
      : `Need spare part (model/identifier: ${part}, verify exact part).`;
  }
  if (part && candidateKind === "frame-identifier") {
    return brand
      ? `Need ${brand} spare part (motor frame: ${part}, verify exact part).`
      : `Need spare part (motor frame: ${part}, verify exact part).`;
  }
  if (part && brand) {
    return `Need ${brand} spare part ${part} urgently.`;
  }
  if (part) {
    return `Need spare part ${part} urgently.`;
  }
  if (brand && fallback) {
    return `Urgent requirement: ${brand} spare part (${fallback}).`;
  }
  return fallback;
}
