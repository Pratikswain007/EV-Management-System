import React, { useEffect, useState } from "react";
import {
  PageHeader,
  LoadingState,
  EmptyState,
  ErrorState,
  StatusBadge,
} from "../../components/UI";
import { useResource } from "./supportApi";
import { date, label, statuses, colors } from "./supportUtils";
import ResponseDeadline from "./ResponseDeadline";

export function Summary({ ticket: t, role }) {
  return (
    <>
      <div className="d-flex gap-2 align-items-center">
        <StatusBadge status={t.status} />
        <span className={"badge text-bg-" + colors[t.priority]}>
          {label(t.priority)} priority
        </span>
        {label(t.category)}
      </div>
      <div className="small mt-2">
        Opened {date(t.createdAt)}
        {t.requestId && " · Request #" + t.requestId}
        {t.invoiceId && " · Invoice #" + t.invoiceId}
      </div>
      {role === "admin" && (
        <div>
          Customer #{t.customerId}
          {t.companyId && " · Company #" + t.companyId} ·{" "}
          {t.assignedAdminId ? "Admin #" + t.assignedAdminId : "Unassigned"}
        </div>
      )}
      <ResponseDeadline ticket={t} />
    </>
  );
}

export default function TicketList({ api, root, role }) {
  const saved = history.state?.supportQueue;
  const [status, filter] = useState(saved?.status ?? "");
  const [page, go] = useState(saved?.page ?? 0);
  useEffect(() => {
    history.replaceState({ ...history.state, supportQueue: { status, page } }, "");
  }, [status, page]);
  const [end, setEnd] = useState(null);
  const { data, error, refresh } = useResource(
    api,
    "tickets?size=20&page=" + page + (status ? "&status=" + status : ""),
  );
  useEffect(() => {
    if (page && data?.length === 0) {
      setEnd(page - 1);
      go(page - 1);
    }
  }, [page, data]);
  return (
    <>
      <div className="d-flex justify-content-between align-items-center gap-2">
        <PageHeader>
          {role === "customer" ? "My support tickets" : "Support tickets"}
        </PageHeader>
        {role === "customer" && (
          <a className="btn btn-success" href={root + "/new"}>
            New ticket
          </a>
        )}
      </div>
      <div className="d-flex gap-2 align-items-end mb-3">
        <label>
          Status
          <select
            className="form-select"
            value={status}
            onChange={(e) => {
              filter(e.target.value);
              go(0);
              setEnd(null);
            }}
          >
            <option value="">All statuses</option>
            {statuses.map((s) => (
              <option key={s} value={s}>
                {label(s)}
              </option>
            ))}
          </select>
        </label>
        <button
          className="btn btn-outline-success"
          onClick={() => {
            setEnd(null);
            refresh();
          }}
        >
          Refresh
        </button>
      </div>
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState>Loading tickets…</LoadingState>
      ) : !data.length ? (
        <EmptyState>
          {status ? "No tickets with this status." : "No tickets yet."}
        </EmptyState>
      ) : (
        data.map((t) => (
          <article key={t.id} className="panel mb-3">
            <h2 className="h5">
              <a href={root + "/" + t.id}>
                #{t.id} · {t.subject}
              </a>
            </h2>
            <Summary ticket={t} role={role} />
          </article>
        ))
      )}
      <nav
        aria-label="Ticket pages"
        className="d-flex align-items-center gap-3"
      >
        <button
          className="btn btn-outline-secondary"
          disabled={!page}
          onClick={() => go(page - 1)}
        >
          Previous
        </button>
        Page {page + 1}
        <button
          className="btn btn-outline-secondary"
          disabled={data?.length !== 20 || page === end}
          onClick={() => go(page + 1)}
        >
          Next
        </button>
      </nav>
    </>
  );
}
