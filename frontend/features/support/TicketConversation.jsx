import React from "react";
import { date, label } from "./supportUtils";
export default function TicketConversation({ entry }) {
  const internal = entry.visibility !== "PUBLIC";
  return (
    <article
      className={
        "rounded p-3 mb-2 " +
        (internal ? "alert alert-warning" : "bg-body-tertiary")
      }
    >
      <strong>{label(entry.authorType)}</strong> · {date(entry.createdAt)}
      {internal && (
        <div className="fw-bold">
          Internal note ·{" "}
          {entry.visibility === "ADMIN"
            ? "Administrators only"
            : "Company and administrators"}
        </div>
      )}
      <p className="support-text mb-0">{entry.body}</p>
    </article>
  );
}
