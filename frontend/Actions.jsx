import React, { useState } from "react";
export default function Actions({ item, api, refresh, company = false }) {
  const [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  const q = item.quotation;
  const decide = company ? item.status === "PENDING" : q?.status === "ISSUED";
  const quote = company && item.status === "ACCEPTED" && !q;
  const schedule =
    company && item.status === "ACCEPTED" && q?.status === "APPROVED";
  async function submit(e) {
    e.preventDefault();
    const action = e.nativeEvent.submitter?.value;
    if (!action) return;
    if (action === "accept" || action === "quotation/approve") {
      if (
        !window.confirm(
          company
            ? "Accept this installation request?"
            : "Approve this quotation for " + q.currency + " " + q.total + "?",
        )
      )
        return;
    }
    let body = Object.fromEntries(new FormData(e.currentTarget));
    setError("");
    if (action.endsWith("reject") && !body.rejectionReason.trim())
      return setError("Enter a rejection reason.");
    if (action === "quotation") {
      if (+body.equipmentCost + +body.labourCost <= 0)
        return setError("Enter a positive equipment or labour cost.");
      if (!window.confirm("Issue this quotation? It cannot be replaced."))
        return;
    }
    if (action === "schedule") {
      for (const key of ["startsAt", "endsAt"])
        body[key] = new Date(body[key]).toISOString();
      if (
        body.startsAt <= new Date().toISOString() ||
        body.endsAt <= body.startsAt
      )
        return setError("Choose a future start and a later end.");
    }
    if (action === "accept" || action === "quotation/approve") body = undefined;
    setBusy(true);
    try {
      await api("installation-requests/" + item.requestId + "/" + action, {
        method: decide ? "PATCH" : "PUT",
        body,
      });
      refresh();
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }
  return (
    <>
      {q && (
        <p>
          Equipment {q.equipmentCost} · Labour {q.labourCost} · Tax{" "}
          {q.taxAmount} {q.rejectionReason}
        </p>
      )}
      {item.rejectionReason && <p>{item.rejectionReason}</p>}
      {(decide || quote || schedule) && (
        <form onSubmit={submit} className="mt-3">
          <fieldset disabled={busy}>
            {decide ? (
              <>
                <button
                  type="submit"
                  formNoValidate
                  className="btn btn-success"
                  value={company ? "accept" : "quotation/approve"}
                >
                  {company ? "Accept request" : "Approve quote"}
                </button>
                <details className="mt-2">
                  <summary className="text-danger">
                    Reject {company ? "request" : "quote"}
                  </summary>
                  <label>
                    Reason
                    <input
                      className="form-control"
                      name="rejectionReason"
                      maxLength={500}
                    />
                  </label>
                  <button
                    className="btn btn-outline-danger mt-2"
                    value={company ? "reject" : "quotation/reject"}
                  >
                    Confirm rejection
                  </button>
                </details>
              </>
            ) : (
              <>
                <div className="row g-3">
                  {(quote
                    ? [
                        ["equipmentCost", "Equipment (INR)"],
                        ["labourCost", "Labour (INR)"],
                        ["taxAmount", "Tax (INR)"],
                      ]
                    : [
                        ["startsAt", "Visit starts"],
                        ["endsAt", "Visit ends"],
                      ]
                  ).map(([name, label]) => (
                    <label className="col-md" key={name}>
                      {label}
                      <input
                        required
                        className="form-control"
                        name={name}
                        {...(quote
                          ? {
                              type: "number",
                              min: 0,
                              max: 9999999999.99,
                              step: "0.01",
                            }
                          : { type: "datetime-local" })}
                      />
                    </label>
                  ))}
                </div>
                {schedule && (
                  <small>
                    {Intl.DateTimeFormat().resolvedOptions().timeZone}
                  </small>
                )}
                <div>
                  <button
                    value={quote ? "quotation" : "schedule"}
                    className="btn btn-success mt-3"
                  >
                    {quote ? "Issue quotation" : "Schedule visit"}
                  </button>
                </div>
              </>
            )}
            {error && (
              <p role="alert" className="text-danger">
                {error}
              </p>
            )}
          </fieldset>
        </form>
      )}
    </>
  );
}
