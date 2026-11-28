// Base API client. Every request goes through here so that session cookies
// (`credentials: "include"`), JSON headers and error handling stay consistent.
//
// Local development: the documented base URL below (Tomcat on port 8080).
// Production (Vercel): VITE_API_BASE_URL=/api, and vercel.json forwards /api
// to the backend, so the session cookie stays on the site's own domain.
const BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/fitsphere/api").replace(/\/$/, "");

// A free-tier backend sleeps when idle. While it wakes up, the proxy in front
// of it answers 502/503/504. Reads are retried quietly; writes never are.
const WAKE_STATUSES = new Set([502, 503, 504]);
const WAKE_DELAYS_MS = [3000, 5000, 8000, 12000];

export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

function wait(ms, signal) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(resolve, ms);
    signal?.addEventListener(
      "abort",
      () => {
        clearTimeout(timer);
        reject(new DOMException("Aborted", "AbortError"));
      },
      { once: true }
    );
  });
}

export async function apiRequest(path, { method = "GET", body, signal } = {}) {
  const headers = { Accept: "application/json" };
  if (body !== undefined) headers["Content-Type"] = "application/json; charset=UTF-8";

  let response;
  for (let attempt = 0; ; attempt += 1) {
    try {
      response = await fetch(BASE_URL + path, {
        method,
        headers,
        credentials: "include",
        body: body === undefined ? undefined : JSON.stringify(body),
        signal,
      });
    } catch (err) {
      if (err.name === "AbortError") throw err;
      throw new ApiError(0, "NETWORK_ERROR", "Cannot reach the server. Check your connection and try again.");
    }
    const waking = method === "GET" && WAKE_STATUSES.has(response.status) && attempt < WAKE_DELAYS_MS.length;
    if (!waking) break;
    await wait(WAKE_DELAYS_MS[attempt], signal);
  }

  if (response.status === 204) return null;

  let data = null;
  const text = await response.text();
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }

  if (!response.ok) {
    const code = data?.error || "REQUEST_FAILED";
    const message =
      data?.message ||
      (WAKE_STATUSES.has(response.status)
        ? "The server is still starting. Wait a few seconds and try again."
        : `Request failed (${response.status}).`);
    throw new ApiError(response.status, code, message);
  }
  return data;
}

export const api = {
  get: (path, opts) => apiRequest(path, { ...opts, method: "GET" }),
  post: (path, body, opts) => apiRequest(path, { ...opts, method: "POST", body: body ?? {} }),
  put: (path, body, opts) => apiRequest(path, { ...opts, method: "PUT", body: body ?? {} }),
  delete: (path, opts) => apiRequest(path, { ...opts, method: "DELETE" }),
};

/** Build a query string from an object, skipping empty values. */
export function qs(params = {}) {
  const entries = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== "");
  if (!entries.length) return "";
  return "?" + new URLSearchParams(entries).toString();
}
