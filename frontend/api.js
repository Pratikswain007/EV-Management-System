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
      responseType: /\/(pdf|receipt)$/.test(path) ? "blob" : "json",
      method: method ?? (body ? "POST" : "GET"),
      data: body,
      signal,
    });
    if (status === 204) return;
    if (!data || typeof data !== "object") {
      throw new Error("Unexpected response from the service.");
    }
    return data;
  } catch (error) {
    if (!axios.isAxiosError(error) || axios.isCancel(error)) throw error;
    if (!error.response)
      throw new Error("Unable to reach the service. Please try again.");
    const { status, data } = error.response;
    const fallback =
      status === 401
        ? "Check your email and password."
        : "Unable to complete the request. Please try again.";
    throw Object.assign(
      new Error(
        status >= 500
          ? "The service is unavailable. Try again shortly."
          : data?.detail || data?.message || fallback,
      ),
      { status },
    );
  }
}
