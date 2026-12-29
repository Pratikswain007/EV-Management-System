import React, { useState } from "react";
import {
  PageHeader,
  StatusBadge,
  LoadingState,
  ErrorState,
  EmptyState,
} from "../../components/UI";
import Records from "./Records";
import {
  useResource,
  endpoints,
  describeError,
  timestamp,
  updateCase,
} from "./operations";

const actions = [
  ["notes", "Add note"],
  ["recheck", "Request recheck"],
  ["escalate", "Escalate", "ESCALATED"],
  ["merchant-review", "Send for merchant review", "MERCHANT_REVIEW"],
  ["resume", "Resume investigation", "INVESTIGATING"],
  ["resolve", "Resolve"],
  ["reopen", "Reopen"],
];

function CaseActions({ api, row, onSaved }) {
  const [action, select] = useState(row.closedAt ? "reopen" : "notes");
  const [busy, lock] = useState(false);
  const [error, fail] = useState("");
  const available = actions.filter(
    ([name, , target]) =>
      Boolean(row.closedAt) === (name === "reopen") && target !== row.status,
  );
  async function submit(event) {
    event.preventDefault();
    const text = event.currentTarget.elements.message?.value.trim();
    if (action !== "recheck" && !text) return fail("Enter a note or reason.");
    const label = available.find(([name]) => action === name)[1];
    if (
      action !== "notes" &&
      !window.confirm(label + " for case #" + row.caseId + "?")
    )
      return;
    lock(true);
    fail("");
    try {
      await updateCase(api, row.caseId, action, text);
      onSaved(
        action === "recheck"
          ? "Recheck queued. Refresh later for the outcome."
          : "Case updated.",
      );
    } catch (e) {
      fail(describeError(label, e));
    } finally {
      lock(false);
    }
  }
  return (
    <form onSubmit={submit}>
      <fieldset disabled={busy}>
        <label>
          Action
          <select
            className="form-select"
            value={action}
            onChange={(e) => {
              select(e.target.value);
              fail("");
            }}
          >
            {available.map(([name, label]) => (
              <option
                key={name}
                value={name}
                disabled={name === "recheck" && !!row.recheckAfter}
              >
                {label}
              </option>
            ))}
          </select>
        </label>
        {action === "resolve" && (
          <p>Resolution requires a verified outcome in the payment ledger.</p>
        )}
        {action !== "recheck" && (
          <label>
            {action === "notes" ? "Investigation note" : "Decision reason"}
            <textarea
              key={action}
              className="form-control"
              required
              maxLength={1000}
              name="message"
            />
          </label>
        )}
        {error && <ErrorState>{error}</ErrorState>}
        <button className="btn btn-success mt-3">
          {busy ? "Saving…" : available.find(([name]) => name === action)[1]}
        </button>
      </fieldset>
    </form>
  );
}

export default function PaymentCaseDetails({ api, id }) {
  const detail = useResource(api, endpoints.detail(id), "Load payment case");
  const profile = useResource(api, "me", "Check case ownership");
  const [message, setMessage] = useState("");
  const row = detail.data;
  function refresh(message = "") {
    setMessage(message);
    detail.refresh();
  }
  return (
    <main className="portal">
      <a href="#admin-payments/cases">← Investigations</a>
      <div className="dashboard-heading">
        <PageHeader>Case #{id}</PageHeader>
        <button className="btn btn-outline-success" onClick={() => refresh()}>
          Refresh
        </button>
      </div>
      {message && <p role="status">{message}</p>}
      {detail.error ? (
        <ErrorState retry={detail.refresh}>{detail.error}</ErrorState>
      ) : !row ? (
        <LoadingState>Loading case…</LoadingState>
      ) : (
        <>
          <section className="panel">
            <StatusBadge status={row.status} />
            <h2 className="h5 mt-3">
              {row.kind} · {row.receipt}
            </h2>
            <p>
              Admin #{row.adminId} · Claimed {timestamp(row.claimedAt)}
            </p>
            <p>{row.initialReason}</p>
            {row.recheckAfter && <p>Recheck pending</p>}
            {row.closedAt && (
              <p>
                {row.resolutionType} · {row.resolutionReason}
              </p>
            )}
            {profile.error ? (
              <ErrorState retry={profile.refresh}>{profile.error}</ErrorState>
            ) : (
              profile.data &&
              (profile.data.adminId === row.adminId ? (
                <CaseActions api={api} row={row} onSaved={refresh} />
              ) : (
                <p>Only the assigned administrator can update this case.</p>
              ))
            )}
          </section>
          <section className="panel">
            <h2 className="h5">Investigation history</h2>
            <Records
              api={api}
              path={endpoints.history(id)}
              label="history entries"
            >
              {(rows) =>
                rows.length ? (
                  <ol className="visit-history">
                    {rows.map((entry) => (
                      <li key={entry.entryId}>
                        <strong>
                          {entry.action.replaceAll("_", " ")} ·{" "}
                          {entry.adminId ? "Admin #" + entry.adminId : "System"}
                        </strong>
                        <div>
                          {timestamp(entry.recordedAt)} ·{" "}
                          {[entry.previousStatus, entry.newStatus]
                            .filter(Boolean)
                            .join(" → ")}
                        </div>
                        {entry.note} {entry.outcome}
                      </li>
                    ))}
                  </ol>
                ) : (
                  <EmptyState>No history yet.</EmptyState>
                )
              }
            </Records>
          </section>
        </>
      )}
    </main>
  );
}
