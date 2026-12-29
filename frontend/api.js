import axios from "axios";

const client = axios.create({ baseURL: "/api/" });

export async function request(
  path,
  { body, token, key, signal, role = "customer", method } = {},
) {
  const headers = {};
  if (token) headers.Authorization = "Bearer " + token;
  if (key) headers["Idempotency-Key"] = key;
  try {
    const { data, status } = await client.request({
      url: /^notifications([/?]|$)/.test(path)
        ? path
        : (role === "admin" ? "admins/" : role === "company" ? "companies/" : "customers/") + path,
      headers,
      responseType: /\/(pdf|receipt|certificate)$/.test(path) ? "blob" : "json",
      method: method ?? (body ? "POST" : "GET"),
      data: body,
      signal,
    });
    if (status === 200 && !data && /^warranties\//.test(path) && (method==="PUT" || /\/(retire|claim-rules|retry-issuance)$/.test(path))) return;
    if (status === 204) return;
    if (status === 202 && path.endsWith("/recheck")) return;
    if (!data || typeof data !== "object") {
      throw new Error("Unexpected response from the service.");
    }
    return data;
  } catch (error) {
    if (!axios.isAxiosError(error) || axios.isCancel(error)) throw error;
    if (!error.response)
      throw new Error("Unable to reach the service. Please try again.");
    const { status, data } = error.response;
    const fallback = {
      401: token ? "Session expired. Please sign in again." : "Check your email and password.",
      403: "Your account doesn’t have access to this action.",
      404: "The requested record could not be found.",
      409: "The record has changed. Refresh the page to check its status.",
      429: "Too many requests. Wait a moment and try again.",
    }[status] || "Unable to complete the request. Please try again.";
    const detail = data?.detail || data?.message;
    throw Object.assign(
      new Error(
        status >= 500
          ? "The service is unavailable. Try again shortly."
          : typeof detail === "string" ? detail : fallback,
      ),
      { status },
    );
  }
}
