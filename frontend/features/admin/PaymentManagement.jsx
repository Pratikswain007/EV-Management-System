import React, { useState } from "react";
import {
  PageHeader,
  StatusBadge,
  EmptyState,
  ErrorState,
} from "../../components/UI";
import Records from "./Records";
import PaymentCaseDetails from "./PaymentCaseDetails";
import { endpoints, claimCase, describeError, timestamp } from "./operations";

function Exception({ api, row }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function claim() {
    if (!window.confirm("Claim the investigation for " + row.receipt + "?"))
      return;
    const current = location.hash;
    setBusy(true);
    try {
      const result = await claimCase(api, row);
      if (location.hash === current)
        location.hash = "admin-payments/cases/" + result.caseId;
    } catch (e) {
      setError(describeError("Claim investigation", e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <article className="panel">
      <StatusBadge status={row.state} />
      <h2 className="h5 mt-2">
        {row.kind} · Invoice #{row.invoiceId}
      </h2>
      <p>
        Receipt {row.receipt}
        <br />
        Gateway ID {row.gatewayId || "Pending"}
      </p>
      <p>
        {row.checkCount} checks · {row.failureCount} failures · Last checked{" "}
        {timestamp(row.lastCheckedAt)}
      </p>
      {row.lastFailure && <p className="text-danger">{row.lastFailure}</p>}
      {error && <ErrorState>{error}</ErrorState>}
      <button className="btn btn-success" disabled={busy} onClick={claim}>
        {busy ? "Claiming…" : "Claim investigation"}
      </button>
    </article>
  );
}

function matches(row, filter, query) {
  const category =
    filter === "OPEN"
      ? row.status !== "RESOLVED"
      : !filter || row.kind === filter || row.status === filter;
  return (
    category &&
    [row.receipt, row.caseId, row.invoiceId, row.gatewayId].some(
      (value) =>
        value != null &&
        String(value).toLowerCase().includes(query.trim().toLowerCase()),
    )
  );
}

export default function PaymentManagement({ api, route }) {
  const [, section, id] = route.split("/");
  const cases = section === "cases";
  const [filter, setFilter] = useState(
    id === "open"
      ? "OPEN"
      : id === "escalated"
        ? "ESCALATED"
        : section === "orders"
          ? "ORDER"
          : section === "refunds"
            ? "REFUND"
            : "",
  );
  const [query, search] = useState("");
  const [version, reload] = useState(0);
  if (cases && /^[1-9]\d*$/.test(id))
    return <PaymentCaseDetails api={api} id={id} />;
  const filters = cases
    ? [
        "OPEN",
        "INVESTIGATING",
        "ESCALATED",
        "MERCHANT_REVIEW",
        "REOPENED",
        "RESOLVED",
      ]
    : ["ORDER", "REFUND"];
  return (
    <main className="portal">
      <PageHeader>Payment management</PageHeader>
      <nav
        className="nav gap-3 align-items-center"
        aria-label="Payment sections"
      >
        <a
          className={"btn " + (!cases ? "btn-success" : "btn-outline-success")}
          href="#admin-payments"
        >
          Reconciliation
        </a>
        <a
          className={"btn " + (cases ? "btn-success" : "btn-outline-success")}
          href="#admin-payments/cases"
        >
          Investigations
        </a>
        <button className="btn ms-auto" onClick={() => reload(version + 1)}>
          Refresh
        </button>
      </nav>
      <div className="pair">
        <label>
          Search loaded records
          <input
            type="search"
            className="form-control"
            placeholder={
              cases ? "Receipt or case ID" : "Receipt, invoice or gateway ID"
            }
            value={query}
            onChange={(e) => search(e.target.value)}
          />
        </label>
        <label>
          {cases ? "Case status" : "Exception type"}
          <select
            className="form-select"
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
          >
            <option value="">All</option>
            {filters.map((f) => (
              <option key={f} value={f}>
                {f.replaceAll("_", " ").toLowerCase()}
              </option>
            ))}
          </select>
        </label>
      </div>
      <Records
        key={version}
        api={api}
        path={cases ? endpoints.cases : endpoints.queue}
        label={cases ? "cases" : "exceptions"}
      >
        {(rows, more) => {
          const results = rows.filter((row) => matches(row, filter, query));
          return (
            <>
              <p role="status" className="mt-3">
                {results.length} matching of {rows.length} loaded
                {more ? " · Load more to extend your search" : ""}
              </p>
              {!results.length && (
                <EmptyState>No matches in the loaded records.</EmptyState>
              )}
              {results.map((row) =>
                cases ? (
                  <a
                    key={row.caseId}
                    className="panel d-block"
                    href={"#admin-payments/cases/" + row.caseId}
                  >
                    <StatusBadge status={row.status} /> Case #{row.caseId} ·{" "}
                    {row.kind}
                    <p>
                      {row.receipt} · Admin #{row.adminId}
                    </p>
                    {row.initialReason} →
                  </a>
                ) : (
                  <Exception key={row.kind + row.receipt} api={api} row={row} />
                ),
              )}
            </>
          );
        }}
      </Records>
    </main>
  );
}
