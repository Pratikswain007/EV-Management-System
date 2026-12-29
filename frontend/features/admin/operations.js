import { useState, useEffect } from "react";

const cases = "payments/cases";
export const endpoints = {
  queue: "payments/reconciliation",
  cases,
  detail: (id) => cases + "/" + id,
  history: (id) => cases + "/" + id + "/history",
  timeline: (id) => "installation-requests/" + id + "/timeline",
};

export function claimCase(api, { kind, receipt }) {
  return api(cases, { body: { kind, receipt } });
}

export function updateCase(api, id, action, text) {
  const body =
    action === "notes"
      ? { text }
      : action === "recheck"
        ? undefined
        : { reason: text };
  return api(endpoints.detail(id) + "/" + action, { method: "POST", body });
}

export function describeError(operation, error) {
  const code = error.status ? " (HTTP " + error.status + ")" : "";
  return operation + code + " — " + error.message;
}

export function useResource(api, path, label) {
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [version, setVersion] = useState(0);
  function refresh() {
    setVersion((v) => v + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    setData(null);
    setError("");
    api(path, { signal })
      .then((result) => {
        if (!signal.aborted) setData(result);
      })
      .catch((error) => {
        if (!signal.aborted) setError(describeError(label, error));
      });
    return () => controller.abort();
  }, [api, path, label, version]);
  return { data, error, refresh };
}

export function timestamp(value) {
  if (!value) return "—";
  // Payment dates have no offset. The ledger records them in UTC.
  const iso = /Z$|[+-]\d\d:\d\d$/.test(value) ? value : value + "Z";
  return new Date(iso).toLocaleString();
}
