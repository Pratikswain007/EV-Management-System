import { StatusBadge, SummaryCard } from "./components/UI";
import { ClipboardList, CalendarDays, Wrench, CircleCheck } from "lucide-react";
const icons = {
  ALL: ClipboardList,
  SCHEDULED: CalendarDays,
  IN_PROGRESS: Wrench,
  COMPLETED: CircleCheck,
};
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
export { StatusBadge as Badge };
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
        <SummaryCard
          key={s}
          icon={icons[s]}
          label={labels[s] || "All requests"}
          value={s === "ALL" ? total : (counts[s] ?? "…")}
        />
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
