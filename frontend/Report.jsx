import React, { useEffect, useState } from "react";
import { ErrorState, LoadingState, StatusBadge } from "./components/UI";

export default function Report({ api, company, id }) {
  const path = "installation-requests/" + id;
  const [report, set] = useState();
  const [busy, lock] = useState(false);
  const [error, fail] = useState("");
  const [key] = useState(() => crypto.randomUUID());
  const [revision, reload] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    fail("");
    api(path + "/completion-report", { signal: controller.signal })
      .then(set)
      .catch((e) => {
        if (controller.signal.aborted) return;
        if (e.status === 404) set(null);
        else fail(e.message);
      });
    return () => controller.abort();
  }, [api, path, revision]);

  async function submit(action, body) {
    lock(true);
    fail("");
    try {
      if (action === "invoice") {
        const result = await api(path + "/invoice", { method: "POST", key });
        if (location.hash === "#company-requests/" + id)
          location.hash = "company-invoices/" + result.invoiceId;
      } else {
        set(
          await api(path + "/" + action, {
            method: action === "completion-report" ? "POST" : "PATCH",
            body,
          }),
        );
      }
    } catch (e) {
      fail(e.message);
    } finally {
      lock(false);
    }
  }

  const version = report?.reportVersion || 0;
  const status = report?.confirmationStatus;
  return (
    <section className="panel">
      <h2 className="h5 fw-bold">Completion report</h2>
      {error && (
        <ErrorState
          retry={report === undefined ? () => reload(revision + 1) : undefined}
        >
          {error}
        </ErrorState>
      )}
      {!error && report === undefined && (
        <LoadingState>Loading report…</LoadingState>
      )}
      {!company && report === null && (
        <p>Waiting for the installer’s report.</p>
      )}
      {report && (
        <>
          <StatusBadge status={status} />
          <p className="mt-2">
            Revision {version} · {report.chargerBrand} {report.chargerModel} ·{" "}
            {report.powerRatingKw} kW · Serial {report.serialNumber}
          </p>
          <p>
            Safety check {report.safetyCheckPassed ? "passed" : "failed"} ·
            Charging test {report.chargingTestPassed ? "passed" : "failed"}
          </p>
          <p>{report.installationRemarks}</p>
          {report.customerFeedback && (
            <p>Customer feedback · {report.customerFeedback}</p>
          )}
        </>
      )}
      <fieldset disabled={busy}>
        {company && (report === null || status === "CORRECTION_REQUESTED") && (
          <form
            onSubmit={(event) => {
              event.preventDefault();
              const form = new FormData(event.currentTarget);
              submit("completion-report", {
                ...Object.fromEntries(form),
                reportVersion: version + 1,
                safetyCheckPassed: form.has("safetyCheckPassed"),
                chargingTestPassed: form.has("chargingTestPassed"),
              });
            }}
          >
            <div className="pair">
              {[
                ["chargerBrand", "Brand"],
                ["chargerModel", "Model"],
                ["serialNumber", "Serial number"],
                ["powerRatingKw", "Power (kW)"],
              ].map(([name, label]) => (
                <label key={name}>
                  {label}
                  <input
                    className="form-control"
                    name={name}
                    required
                    defaultValue={report?.[name]}
                    type={name === "powerRatingKw" ? "number" : "text"}
                    min="0.001"
                    step="0.001"
                    maxLength={name === "serialNumber" ? 128 : 100}
                  />
                </label>
              ))}
            </div>
            <label>
              <input type="checkbox" name="safetyCheckPassed" /> Safety check
              passed
            </label>
            <label>
              <input type="checkbox" name="chargingTestPassed" /> Charging test
              passed
            </label>
            <label>
              Remarks
              <textarea
                className="form-control"
                name="installationRemarks"
                maxLength={2000}
                defaultValue={report?.installationRemarks}
              />
            </label>
            <button className="btn btn-success mt-3">Submit report</button>
          </form>
        )}
        {!company && status === "PENDING_CONFIRMATION" && (
          <>
            {report.safetyCheckPassed && report.chargingTestPassed && (
              <button
                className="btn btn-success"
                onClick={() => submit("confirm", { reportVersion: version })}
              >
                Confirm report
              </button>
            )}
            <form
              onSubmit={(event) => {
                event.preventDefault();
                submit("request-correction", {
                  reportVersion: version,
                  customerFeedback: event.currentTarget.feedback.value,
                });
              }}
            >
              <label>
                What needs correcting?
                <textarea
                  name="feedback"
                  className="form-control"
                  required
                  maxLength={2000}
                />
              </label>
              <button className="btn btn-outline-success mt-2">
                Request correction
              </button>
            </form>
          </>
        )}
        {status === "CONFIRMED" && (
          <div className="d-flex flex-wrap align-items-center gap-3">
            {company && (
              <button
                className="btn btn-success"
                onClick={() => submit("invoice")}
              >
                Create invoice draft
              </button>
            )}
            <a href={company ? "#company-invoices" : "#invoices"}>
              View invoices
            </a>
          </div>
        )}
      </fieldset>
    </section>
  );
}
