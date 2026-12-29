import React, { useState } from "react";
import { ErrorState } from "../../components/UI";
import { actions, colors, label } from "./supportUtils";
import { submitAction } from "./supportApi";
const titles = {
  messages: "Send public reply",
  notes: "Add internal note",
  resolve: "Resolve ticket",
  confirm: "Confirm resolution",
  reopen: "Reopen ticket",
  escalate: "Escalate ticket",
  priority: "Change priority",
  assign: "Assign administrator",
};
const success = {
  messages: "Reply sent.",
  notes: "Internal note saved.",
  resolve: "Ticket resolved.",
  confirm: "Ticket closed.",
  reopen: "Ticket reopened.",
  escalate: "Ticket escalated.",
  priority: "Priority updated.",
  assign: "Administrator assigned.",
};

export default function TicketActions({
  api,
  ticket,
  role,
  onSaved,
  busy,
  setBusy,
}) {
  const options = actions(role, ticket.status);
  const [action, choose] = useState("");
  const [error, setError] = useState("");
  const message = ["messages", "notes"].includes(action);
  async function submit(event) {
    event.preventDefault();
    const value = new FormData(event.currentTarget).get("value")?.trim();
    if (action !== "confirm" && !value)
      return setError("Enter a value before submitting.");
    if (action === "assign" && !Number.isSafeInteger(Number(value)))
      return setError("Enter a valid administrator ID.");
    setBusy(true);
    setError("");
    try {
      await submitAction(api, ticket.id, action, value);
      onSaved(success[action]);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  if (!options.length) return <p>This ticket is closed for replies.</p>;
  return (
    <form className="panel my-3" onSubmit={submit}>
      <fieldset disabled={busy} className="d-grid gap-3">
        <label>
          Ticket action
          <select
            className="form-select"
            value={action}
            onChange={(e) => {
              choose(e.target.value);
              setError("");
            }}
          >
            <option value="">Choose an action</option>
            {options.map((a) => (
              <option key={a} value={a}>
                {titles[a]}
              </option>
            ))}
          </select>
        </label>
        {action && (
          <div key={action}>
            {action === "confirm" ? (
              <p>Confirm that the issue is resolved to close this ticket.</p>
            ) : action === "priority" ? (
              <label>
                New priority
                <select
                  required
                  defaultValue=""
                  className="form-select"
                  name="value"
                >
                  <option value="">Select priority</option>
                  {Object.keys(colors)
                    .filter((p) => p !== ticket.priority)
                    .map((p) => (
                      <option value={p} key={p}>
                        {label(p)}
                      </option>
                    ))}
                </select>
              </label>
            ) : action === "assign" ? (
              <label>
                Active administrator ID
                <input
                  className="form-control"
                  required
                  name="value"
                  pattern="[1-9][0-9]*"
                  inputMode="numeric"
                />
              </label>
            ) : (
              <>
                {action === "notes" && (
                  <div className="alert alert-warning">
                    {role === "admin"
                      ? "Only administrators can read this note."
                      : "Only your company and administrators can read this note."}
                  </div>
                )}
                <label>
                  {message
                    ? action === "notes"
                      ? "Internal note"
                      : "Public reply visible to everyone on this ticket"
                    : "Reason shown in ticket history"}{" "}
                  (up to {message ? "3,000" : "500"} characters)
                  <textarea
                    className="form-control"
                    name="value"
                    rows={4}
                    required
                    maxLength={message ? 3000 : 500}
                  />
                </label>
              </>
            )}
            {error && <ErrorState>{error}</ErrorState>}
            <button className="btn btn-success mt-3">
              {busy ? "Saving…" : titles[action]}
            </button>
          </div>
        )}
      </fieldset>
    </form>
  );
}
