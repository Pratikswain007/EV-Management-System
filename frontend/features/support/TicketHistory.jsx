import React from "react";
import { date, label } from "./supportUtils";
export default function TicketHistory({ entry: e }) {
  return (
    <article className="border-start border-3 ps-3 mb-3">
      <strong>{label(e.action)}</strong> · {label(e.actorType)} ·{" "}
      {date(e.createdAt)}
      {e.newStatus && (
        <div>
          {e.previousStatus &&
            e.previousStatus !== e.newStatus &&
            label(e.previousStatus) + " → "}
          {label(e.newStatus)}
        </div>
      )}
      {e.reason && <p className="support-text">{e.reason}</p>}
    </article>
  );
}
