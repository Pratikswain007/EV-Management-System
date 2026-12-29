import React, { useState } from "react";
import {
  PageHeader,
  StatusBadge,
  ErrorState,
  LoadingState,
  EmptyState,
} from "../../components/UI";
import { endpoints, describeError, timestamp } from "./operations";

export default function InstallationTracking({ api }) {
  const [timeline, setTimeline] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function lookup(event) {
    event.preventDefault();
    const id = event.currentTarget.elements.requestId.value;
    setTimeline(null);
    setBusy(true);
    setError("");
    try {
      setTimeline(await api(endpoints.timeline(id)));
    } catch (e) {
      setError(describeError("Load installation #" + id, e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="portal">
      <PageHeader>Installation tracking</PageHeader>
      <p>Access to installation timelines is recorded for auditing.</p>
      <form
        className="panel d-flex flex-wrap gap-3 align-items-end"
        onSubmit={lookup}
      >
        <label className="mt-0 flex-grow-1">
          Installation request ID
          <input
            name="requestId"
            inputMode="numeric"
            pattern="[1-9][0-9]*"
            maxLength={19}
            required
            className="form-control"
            disabled={busy}
          />
        </label>
        <button disabled={busy} className="btn btn-success">
          View timeline
        </button>
      </form>
      {busy && <LoadingState>Loading installation…</LoadingState>}
      {error && <ErrorState>{error}</ErrorState>}
      {timeline && (
        <section className="panel">
          <h2 className="h5">
            Installation #{timeline.requestId}{" "}
            <StatusBadge status={timeline.currentStatus} />
          </h2>
          {timeline.events.length ? (
            <ol className="visit-history">
              {timeline.events.map((event, index) => (
                <li key={index}>
                  <strong>{event.type.replaceAll("_", " ")}</strong>
                  {event.attemptNumber && " · Attempt " + event.attemptNumber}
                  {event.reportVersion &&
                    " · Report version " + event.reportVersion}
                  <time className="d-block" dateTime={event.occurredAt}>
                    {timestamp(event.occurredAt)}
                  </time>
                </li>
              ))}
            </ol>
          ) : (
            <EmptyState>No events recorded.</EmptyState>
          )}
        </section>
      )}
    </main>
  );
}
