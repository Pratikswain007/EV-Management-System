import React, { useState, useEffect } from "react";
const labels = {
  PENDING: "Pending",
  ACCEPTED: "Accepted",
  REJECTED: "Rejected",
  CANCELLED: "Cancelled",
  SCHEDULED: "Scheduled",
  IN_PROGRESS: "In progress",
  COMPLETED: "Completed",
};
export function Badge({ status }) {
  const color =
    {
      PENDING: "warning",
      ACCEPTED: "primary",
      REJECTED: "danger",
      SCHEDULED: "info",
      IN_PROGRESS: "primary",
      COMPLETED: "success",
    }[status] || "secondary";
  return (
    <span className={"badge rounded-pill text-bg-" + color}>
      {labels[status] || status}
    </span>
  );
}
const stages = ["SCHEDULED", "IN_PROGRESS", "COMPLETED"];
export function Summary({ api, total }) {
  const [counts, setCounts] = useState({});
  useEffect(() => {
    const controller = new AbortController();
    for (const status of stages) {
      api("installation-requests?size=1&status=" + status, {
        signal: controller.signal,
      })
        .then((result) => {
          if (!controller.signal.aborted)
            setCounts((old) => ({
              ...old,
              [status]: result.page.totalElements,
            }));
        })
        .catch(() => {
          if (!controller.signal.aborted)
            setCounts((old) => ({ ...old, [status]: "Unavailable" }));
        });
    }
    return () => controller.abort();
  }, [api]);
  return (
    <div className="row g-2 my-3">
      {["ALL", ...stages].map((s) => (
        <div className="col-6 col-md-3" key={s}>
          <div className="rounded-3 border p-3 bg-white h-100">
            {labels[s] || "All requests"}
            <strong className="d-block fs-5 text-success">
              {s === "ALL" ? total : (counts[s] ?? "…")}
            </strong>
          </div>
        </div>
      ))}
    </div>
  );
}
export function date(value) {
  return new Date(value).toLocaleString(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  });
}
export default function Timeline({ item }) {
  const q = item.quotation,
    visit = item.schedule;
  const events = [["Request submitted", item.createdAt]];
  if (item.status === "REJECTED")
    events.push(["Request rejected", item.rejectedAt]);
  else if (item.status === "CANCELLED")
    events.push(["Request cancelled", item.cancelledAt]);
  else {
    if (item.acceptedAt) events.push(["Request accepted", item.acceptedAt]);
    if (q) events.push(["Quotation issued", q.quotedAt]);
    if (q?.status === "REJECTED")
      events.push(["Quotation rejected", q.decidedAt]);
    if (q?.status === "APPROVED")
      events.push(["Quotation approved", q.decidedAt]);
    if (visit)
      events.push(
        ["Visit scheduled"],
        [
          visit.technicianName
            ? "Assigned to " + visit.technicianName
            : "Awaiting technician",
        ],
      );
    if (item.startedAt) events.push(["Installation started", item.startedAt]);
    if (item.completedAt)
      events.push(["Installation completed", item.completedAt]);
  }
  return (
    <ol className="visit-history">
      {events.map(([title, time], index) => (
        <li key={index}>
          <strong>{title}</strong>
          {time && (
            <time className="d-block text-secondary" dateTime={time}>
              {date(time)}
            </time>
          )}
        </li>
      ))}
    </ol>
  );
}
