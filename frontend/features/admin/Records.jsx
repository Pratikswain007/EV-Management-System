import React, { useState, useEffect } from "react";
import { ErrorState, LoadingState } from "../../components/UI";
import { describeError } from "./operations";

const size = 25;
export default function Records({ api, path, label, children }) {
  const [rows, setRows] = useState([]);
  const [page, setPage] = useState(0);
  const [more, setMore] = useState(false);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState("");
  const [revision, reload] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    setBusy(true);
    setError("");
    api(path + "?" + new URLSearchParams({ page, size }), { signal })
      .then((batch) => {
        if (signal.aborted) return;
        if (!Array.isArray(batch)) throw new Error("Unexpected list format.");
        setMore(batch.length === size);
        setRows((previous) => {
          if (!page) return batch;
          // New cases can shift offsets between page requests.
          const key = (row) =>
            row.entryId ?? row.caseId ?? row.kind + "/" + row.receipt;
          return Array.from(
            new Map(
              [...previous, ...batch].map((row) => [key(row), row]),
            ).values(),
          );
        });
      })
      .catch((e) => {
        if (!signal.aborted) setError(describeError("Load " + label, e));
      })
      .finally(() => {
        if (!signal.aborted) setBusy(false);
      });
    return () => controller.abort();
  }, [api, path, page, revision, label]);
  return (
    <>
      {((!busy && !error) || rows.length > 0) && children(rows, more)}
      {busy && <LoadingState>Loading {label}…</LoadingState>}
      {error && (
        <ErrorState retry={() => reload((n) => n + 1)}>{error}</ErrorState>
      )}
      {more && !error && (
        <button
          disabled={busy}
          className="btn btn-outline-success mt-3"
          onClick={() => setPage(page + 1)}
        >
          Load more {label}
        </button>
      )}
    </>
  );
}
