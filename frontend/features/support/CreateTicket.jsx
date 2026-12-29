import React, { useRef, useState } from "react";
import {
  PageHeader,
  ErrorState,
  LoadingState,
  EmptyState,
} from "../../components/UI";
import { categories, label } from "./supportUtils";
import { useResource } from "./supportApi";

function Reference({ api, invoice }) {
  const [page, go] = useState(0);
  const path = invoice ? "invoices" : "installation-requests";
  const { data, error, refresh } = useResource(
    api,
    path + "?size=10&page=" + page,
  );
  const rows = data?.content.filter((row) => !invoice || row.issueDate);
  return (
    <div>
      <label>
        {invoice ? "Issued invoice" : "Installation request"}
        <select
          required
          className="form-select"
          name={invoice ? "invoiceId" : "requestId"}
          key={page}
          defaultValue=""
        >
          <option value="">Choose a record</option>
          {rows?.map((row) => (
            <option
              key={invoice ? row.invoiceId : row.requestId}
              value={invoice ? row.invoiceId : row.requestId}
            >
              {invoice ? row.invoiceNumber : "Request #" + row.requestId} ·{" "}
              {row.companyName}
            </option>
          ))}
        </select>
      </label>
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState>Loading records…</LoadingState>
      ) : (
        !rows.length && (
          <EmptyState>No eligible records on this page.</EmptyState>
        )
      )}
      {(page > 0 || data?.page.totalPages > 1) && (
        <div className="d-flex gap-2 align-items-center mt-2">
          <button
            type="button"
            className="btn btn-outline-secondary"
            disabled={!page}
            onClick={() => go(page - 1)}
          >
            Previous
          </button>
          Page {page + 1}
          <button
            type="button"
            className="btn btn-outline-secondary"
            disabled={!data || page + 1 >= data.page.totalPages}
            onClick={() => go(page + 1)}
          >
            Next
          </button>
        </div>
      )}
    </div>
  );
}

export default function CreateTicket({ api, root }) {
  const [category, choose] = useState("");
  const [error, setError] = useState("");
  const [created, setCreated] = useState(null);
  const [busy, setBusy] = useState(false);
  const previous = useRef();
  const invoice = ["PAYMENT", "REFUND"].includes(category);
  async function submit(event) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    const body = {
      category,
      subject: fields.get("subject").trim(),
      description: fields.get("description").trim(),
      invoiceId: Number(fields.get("invoiceId")) || null,
      requestId: Number(fields.get("requestId")) || null,
    };
    if (!body.subject || !body.description)
      return setError("Enter a subject and description.");
    setBusy(true);
    setError("");
    try {
      const payload = JSON.stringify(body);
      if (previous.current?.payload !== payload)
        previous.current = { payload, key: crypto.randomUUID() };
      setCreated(await api("tickets", { body, key: previous.current.key }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  if (created)
    return (
      <div className="alert alert-success mt-3" role="status">
        Ticket #{created.id} created.{" "}
        <a href={root + "/" + created.id}>Open ticket</a>
      </div>
    );
  return (
    <>
      <PageHeader>New support ticket</PageHeader>
      <form className="panel" onSubmit={submit}>
        <fieldset disabled={busy} className="d-grid gap-3">
          <label>
            Category
            <select
              className="form-select"
              required
              value={category}
              onChange={(e) => choose(e.target.value)}
            >
              <option value="">Choose a category</option>
              {categories.map((c) => (
                <option key={c} value={c}>
                  {label(c)}
                </option>
              ))}
            </select>
          </label>
          {(invoice || category === "COMPANY_COMPLAINT") && (
            <div className="alert alert-info mb-0">
              Only you and administrators can see this ticket.
            </div>
          )}
          {category && category !== "GENERAL" && (
            <Reference key={category} api={api} invoice={invoice} />
          )}
          <label>
            Subject
            <input
              className="form-control"
              name="subject"
              required
              maxLength={160}
            />
          </label>
          <label>
            Description (up to 3,000 characters)
            <textarea
              className="form-control"
              rows={6}
              required
              maxLength={3000}
              name="description"
            />
          </label>
          {error && <ErrorState>{error}</ErrorState>}
          <div>
            <button className="btn btn-success">
              {busy ? "Submitting…" : "Submit ticket"}
            </button>{" "}
            <a className="btn btn-outline-secondary" href={root}>
              Cancel
            </a>
          </div>
        </fieldset>
      </form>
    </>
  );
}
