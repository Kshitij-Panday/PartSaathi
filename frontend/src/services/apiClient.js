import { IS_JUDGE_MODE } from "../config/appMode.js";

const DEFAULT_API_BASE = import.meta.env.DEV && !IS_JUDGE_MODE ? "http://localhost:8080" : "";
export const API_BASE_URL = (import.meta.env.VITE_API || DEFAULT_API_BASE).replace(/\/+$/, "");

let account;
let workspace;
export function setAccount(username, role) {
  account = username;
  workspace = role;
}
export function sessionKey() { return "partsaathi_active_sos_id:" + account + ":" + workspace; }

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
    credentials: "include",
    headers: {
      "X-PartSaathi": "1",
      ...(account ? { "X-Account": account, "X-Workspace": workspace } : {}),
      ...(isFormData ? {} : { "Content-Type": "application/json" }),
    },
  };

  if (body !== undefined && body !== null) {
    options.body = isFormData ? body : JSON.stringify(body);
  }

  const requester = account;
  const requestedWorkspace = workspace;
  let response;
  try {
    response = await fetch(url, options);
  } catch {
    const msg = IS_JUDGE_MODE
      ? "Unable to reach PartSaathi service. Please try again in a moment."
      : `Unable to reach PartSaathi backend at ${API_BASE_URL}. Confirm the Spring Boot server is running.`;
    throw new ApiError(msg, { status: 0, isNetworkError: true });
  }

  if (requester !== account || requestedWorkspace !== workspace) {
    throw new ApiError("Workspace changed.");
  }
  if (response.status === 401 && requester && requester === account) {
    window.dispatchEvent(new Event("account-expired"));
  }
  if (response.status === 403 && account) {
    throw new ApiError("This account does not have access to that operation.", { status: 403 });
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
