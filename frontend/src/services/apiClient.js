export const API_BASE_URL = (import.meta.env.VITE_API || "http://localhost:8080").replace(/\/+$/, "");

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
  const options = {
    method,
    headers: {
      "Content-Type": "application/json",
    },
  };

  if (body !== undefined && body !== null) {
    options.body = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(url, options);
  } catch {
    throw new ApiError(
      `Unable to reach PartSaathi backend at ${API_BASE_URL}. Confirm the Spring Boot server is running.`,
      { status: 0, isNetworkError: true }
    );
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
