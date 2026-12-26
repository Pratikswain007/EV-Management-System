import {
  PageHeader,
  LoadingState,
  EmptyState,
  ErrorState,
} from "./components/UI";
import { Badge, Summary } from "./InstallationTimeline";
import Actions from "./Actions";
import React, { useState, useEffect, useRef } from "react";

function Field({ name, title, maxLength = 100, ...props }) {
  return (
    <label>
      {title}
      <input
        className="form-control"
        name={name}
        required
        maxLength={maxLength}
        {...props}
      />
    </label>
  );
}
function LocationFields({ city, state }) {
  return (
    <div className="pair">
      <Field name="city" title="City" defaultValue={city} />
      <Field name="state" title="State" defaultValue={state} />
    </div>
  );
}

function Booking({ installer, back, api }) {
  const previous = useRef({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event) {
    event.preventDefault();
    const body = {
      companyId: installer.companyId,
      ...Object.fromEntries(new FormData(event.currentTarget)),
    };
    if (!body.preferredInstallationDate) delete body.preferredInstallationDate;
    const payload = JSON.stringify(body);
    if (previous.current.payload !== payload)
      previous.current = { payload, key: crypto.randomUUID() };
    setBusy(true);
    try {
      await api("installation-requests", { body, key: previous.current.key });
      location.hash = "submitted";
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }
  return (
    <form className="panel" onSubmit={submit}>
      <button type="button" className="btn px-0" disabled={busy} onClick={back}>
        ← Back to results
      </button>
      <PageHeader>Request installation</PageHeader>
      <p>{installer.companyName}</p>
      <fieldset disabled={busy}>
        <Field
          title="Installation address"
          name="installationAddress"
          maxLength={500}
        />
        <LocationFields {...installer} />
        <div className="pair">
          <Field title="Country" name="country" />
          <Field title="Postal code" name="postalCode" maxLength={20} />
        </div>
        <div className="pair">
          <label>
            Charger type
            <select className="form-select" name="chargerType">
              <option>AC</option>
              <option>DC</option>
            </select>
          </label>
          <Field
            title="Preferred date (optional)"
            name="preferredInstallationDate"
            type="date"
            min={new Date().toLocaleDateString("sv-SE")}
            required={false}
          />
        </div>
        <label>
          Notes (optional)
          <textarea
            className="form-control"
            name="additionalNotes"
            maxLength={2000}
          />
        </label>
        {error && (
          <p role="alert" className="text-danger">
            {error}
          </p>
        )}
        <button className="btn btn-success mt-4">
          {busy ? "Submitting…" : "Submit request"}
        </button>
      </fieldset>
    </form>
  );
}

export default function Portal({ route, api }) {
  const search = route === "#installers";
  const [installer, select] = useState(null);
  const [filters, setFilters] = useState(null);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  const [refresh, reload] = useState(0);
  useEffect(() => {
    if (search && !filters) return;
    const controller = new AbortController();
    const query = new URLSearchParams({ ...filters, page, size: 10 });
    setResult(null);
    setError("");
    api((search ? "installers" : "installation-requests") + "?" + query, {
      signal: controller.signal,
    })
      .then((data) => {
        if (!controller.signal.aborted) setResult(data);
      })
      .catch((e) => {
        if (!controller.signal.aborted) setError(e.message);
      });
    return () => controller.abort();
  }, [api, search, filters, page, refresh]);
  if (installer)
    return (
      <Booking installer={installer} api={api} back={() => select(null)} />
    );
  return (
    <main className="portal">
      {route === "#submitted" && (
        <div role="status" className="alert alert-success">
          Installation request submitted.
        </div>
      )}
      <PageHeader>{search ? "Find installers" : "My requests"}</PageHeader>
      {search ? (
        <form
          className="panel"
          onSubmit={(e) => {
            e.preventDefault();
            setPage(0);
            setFilters(Object.fromEntries(new FormData(e.currentTarget)));
          }}
        >
          <LocationFields {...filters} />
          <button className="btn btn-success mt-3">Search installers</button>
        </form>
      ) : (
        <a className="btn btn-success" href="#installers">
          + New installation
        </a>
      )}
      {error ? (
        <ErrorState retry={() => reload(refresh + 1)}>{error}</ErrorState>
      ) : (
        !result && (filters || !search) && <LoadingState>Loading…</LoadingState>
      )}
      {result?.content.length === 0 && (
        <EmptyState>
          {search
            ? "No verified installers found. Check the city and state."
            : "You have no installation requests yet."}
        </EmptyState>
      )}
      {!search && result && (
        <Summary api={api} total={result.page.totalElements} />
      )}
      {result?.content.map((item) => (
        <article className="panel" key={item.requestId ?? item.companyId}>
          <h2 className="h5 fw-bold">{item.companyName}</h2>
          <p>
            {item.city}, {item.state}
          </p>
          {search ? (
            <>
              <p>{item.description}</p>
              <button
                className="btn btn-outline-success"
                onClick={() => select(item)}
              >
                Request installation
              </button>
            </>
          ) : (
            <>
              <strong>
                #{item.requestId} · {item.chargerType} charger ·{" "}
                <Badge status={item.status} />
              </strong>
              <div>
                <a href={"#requests/" + item.requestId}>
                  View details and progress →
                </a>
              </div>
              <div>{item.installationAddress}</div>
              {item.quotation && (
                <div>
                  Quote · {item.quotation.currency} {item.quotation.total} ·{" "}
                  {item.quotation.status}
                </div>
              )}
              <Actions
                item={item}
                api={api}
                refresh={() => reload((n) => n + 1)}
              />
              {item.schedule && (
                <div>
                  Installation ·{" "}
                  {new Date(item.schedule.startsAt).toLocaleString()}
                  {item.schedule.technicianName && (
                    <div>Technician · {item.schedule.technicianName}</div>
                  )}
                </div>
              )}
            </>
          )}
        </article>
      ))}
      {result?.page.totalPages > 1 && (
        <nav className="mt-3" aria-label={search ? "Installer pages" : "Request pages"}>
          <button
            className="btn"
            disabled={!page}
            onClick={() => setPage(page - 1)}
          >
            Previous
          </button>
          {page + 1} / {result.page.totalPages}
          <button
            className="btn"
            disabled={page + 1 >= result.page.totalPages}
            onClick={() => setPage(page + 1)}
          >
            Next
          </button>
        </nav>
      )}
    </main>
  );
}
