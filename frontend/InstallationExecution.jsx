import React, { useState } from "react";
export default function Execution({ item, api, onSuccess }) {
  const [busy, setBusy] = useState(false),
    [error, fail] = useState("");
  const start = item.status === "SCHEDULED";
  if (!start && item.status !== "IN_PROGRESS") return null;
  if (start && !item.schedule?.technicianId)
    return (
      <p className="mt-3">
        <a href="#company-calendar">Assign a technician in Calendar</a> before
        starting work.
      </p>
    );
  const action = start ? "start" : "complete";
  async function submit() {
    if (
      !window.confirm(
        (start ? "Start" : "Complete") +
          " installation #" +
          item.requestId +
          " at " +
          item.installationAddress +
          " now?",
      )
    )
      return;
    setBusy(true);
    fail("");
    try {
      const result = await api(
        "installation-requests/" + item.requestId + "/" + action,
        { method: "PATCH" },
      );
      onSuccess(
        result,
        start ? "Installation started." : "Installation completed.",
      );
    } catch (e) {
      fail(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="mt-3">
      <button className="btn btn-success" disabled={busy} onClick={submit}>
        {busy
          ? "Saving…"
          : start
            ? "Start installation"
            : "Complete installation"}
      </button>
      {error && (
        <p role="alert" className="mt-2 text-danger">
          {error}
        </p>
      )}
    </div>
  );
}
