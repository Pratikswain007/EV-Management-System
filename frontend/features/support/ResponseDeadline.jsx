import React from "react";
import { date } from "./supportUtils";
export default function ResponseDeadline({ ticket }) {
  const {
    firstResponseDueAt: due,
    firstRespondedAt: response,
    remindedAt: reminder,
    breachedAt: breach,
  } = ticket;
  return (
    <div className="small mt-2">
      {response ? (
        <strong className="text-success">
          First response · {date(response)}
        </strong>
      ) : (
        <strong>Awaiting first response</strong>
      )}
      {due && <div>Due · {date(due)}</div>}
      {reminder && <div>Reminder sent · {date(reminder)}</div>}
      {breach && (
        <div className="text-danger fw-bold">
          Deadline missed · {date(breach)}
        </div>
      )}
    </div>
  );
}
