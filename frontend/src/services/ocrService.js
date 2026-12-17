export const MAX_IMAGE_BYTES = 10 * 1024 * 1024; // 10 MB

const ALLOWED_MIME_TYPES = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp"]);
const ALLOWED_EXTENSIONS = /\.(jpe?g|png|webp)$/i;

let ocrInstance = null;
let initPromise = null;

export function validateImageFile(file) {
  if (!file) {
    return { valid: false, error: "Please select an image file." };
  }

  const mimeOk = file.type ? ALLOWED_MIME_TYPES.has(file.type.toLowerCase()) : false;
  const extOk = typeof file.name === "string" ? ALLOWED_EXTENSIONS.test(file.name) : false;

  if (!mimeOk && !extOk) {
    return {
      valid: false,
      error: `Unsupported file type "${file.type || file.name}". Please upload a JPG, JPEG, PNG, or WebP image.`,
    };
  }

  if (typeof file.size !== "number" || file.size <= 0) {
    return { valid: false, error: "Selected image file is empty or unreadable." };
  }

  if (file.size > MAX_IMAGE_BYTES) {
    const mb = (file.size / (1024 * 1024)).toFixed(1);
    return {
      valid: false,
      error: `Image is ${mb} MB, which exceeds the 10 MB maximum upload limit.`,
    };
  }

  return { valid: true, error: "" };
}

export async function initializeOcrEngine() {
  if (ocrInstance) {
    return { instance: ocrInstance, initMs: 0, cached: true };
  }

  if (!initPromise) {
    const start = performance.now();
    initPromise = (async () => {
      const { PaddleOCR } = await import("@paddleocr/paddleocr-js");
      const instance = await PaddleOCR.create({
        lang: "en",
        ocrVersion: "PP-OCRv5",
        worker: true,
        ortOptions: {
          backend: "wasm",
          numThreads: 1,
          simd: true,
        },
      });
      await instance.initialize();
      ocrInstance = instance;
      return {
        instance,
        initMs: Math.round(performance.now() - start),
        cached: false,
      };
    })().catch((err) => {
      initPromise = null;
      ocrInstance = null;
      throw err;
    });
  }

  return initPromise;
}

export async function runPartLabelOcr(file) {
  const validation = validateImageFile(file);
  if (!validation.valid) {
    throw new Error(validation.error);
  }

  const { instance, initMs } = await initializeOcrEngine();
  const start = performance.now();
  const results = await instance.predict(file);
  const ocrMs = Math.round(performance.now() - start);

  const first = Array.isArray(results) ? results[0] : null;
  const items = Array.isArray(first?.items)
    ? first.items.map((item) => ({
        text: typeof item.text === "string" ? item.text : "",
        score: typeof item.score === "number" ? item.score : null,
      }))
    : [];

  const rawText = items
    .map((item) => item.text.trim())
    .filter(Boolean)
    .join("\n");

  const scoredItems = items.filter((item) => item.score !== null);
  const averageConfidence =
    scoredItems.length > 0
      ? scoredItems.reduce((sum, item) => sum + item.score, 0) / scoredItems.length
      : null;

  return {
    rawText,
    items,
    averageConfidence,
    isUncertain: !rawText || (averageConfidence !== null && averageConfidence < 0.7),
    initMs,
    ocrMs,
    metrics: first?.metrics ?? null,
  };
}

export async function disposeOcrEngine() {
  initPromise = null;
  if (!ocrInstance) return;
  const instance = ocrInstance;
  ocrInstance = null;
  try {
    await instance.dispose();
  } catch {
    // Ignore disposal errors during cleanup.
  }
}
