import { IS_JUDGE_MODE } from "../config/appMode.js";

const DEFAULT_API_BASE = import.meta.env.VITE_APP_MODE === "judge" ? "" : "http://localhost:8080";
export const API_BASE_URL = (import.meta.env.VITE_API || DEFAULT_API_BASE).replace(/\/+$/, "");

export class ApiError extends Error {
  constructor(message, { status = 0, payload = null, isNetworkError = false } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.payload = payload;
    this.isNetworkError = isNetworkError;
  }
}

export async function apiRequest(path, { method = "GET", body } = {}) {
  const url = `${API_BASE_URL}${path}`;
  const isFormData = typeof FormData !== "undefined" && body instanceof FormData;
  const options = {
    method,
    headers: isFormData
      ? {}
      : {
          "Content-Type": "application/json",
        },
  };

  if (body !== undefined && body !== null) {
    options.body = isFormData ? body : JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(url, options);
  } catch {
    const msg = IS_JUDGE_MODE
      ? "Unable to reach PartSaathi service. Please try again in a moment."
      : `Unable to reach PartSaathi backend at ${API_BASE_URL}. Confirm the Spring Boot server is running.`;
    throw new ApiError(msg, { status: 0, isNetworkError: true });
  }

  const rawText = await response.text();
  let parsed = null;
  if (rawText) {
    try {
      parsed = JSON.parse(rawText);
    } catch {
      throw new ApiError(`Received non-JSON response from server (HTTP ${response.status}).`, {
        status: response.status,
        payload: rawText,
      });
    }
  }

  if (!response.ok) {
    const detail =
      (parsed && typeof parsed.detail === "string" && parsed.detail) ||
      `Request failed with HTTP ${response.status}`;
    throw new ApiError(detail, {
      status: response.status,
      payload: parsed,
    });
  }

  return {
    data: parsed,
    status: response.status,
    method,
    path,
    url,
    timestamp: new Date().toISOString(),
  };
}
