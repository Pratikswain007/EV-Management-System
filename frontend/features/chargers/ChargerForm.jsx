import React, { useState } from "react";
import { ErrorState } from "../../components/UI";
const labels = {
  register: "Register charger",
  correct: "Correct charger details",
  replace: "Replace charger",
  decommission: "Decommission charger",
};
export default function ChargerForm({ api, asset, onSaved }) {
  const [action, choose] = useState(asset ? "" : "register");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(e) {
    e.preventDefault();
    const fields = Object.fromEntries(
      [...new FormData(e.currentTarget)].map(([k, v]) => [k, v.trim()]),
    );
    if (Object.values(fields).some((v) => !v))
      return setError("Complete each field before saving.");
    setBusy(true);
    setError("");
    try {
      let result;
      if (action === "register")
        result = await api("chargers/installations/" + fields.requestId, {
          method: "POST",
        });
      else {
        const path =
          "chargers/" + asset.id + (action === "correct" ? "" : "/" + action);
        result = await api(path, {
          method: action === "correct" ? "PATCH" : "POST",
          body: { ...fields, version: asset.version },
        });
      }
      onSaved(result);
    } catch (ex) {
      setError(
        ex.message +
          (ex.status === 409 && asset
            ? " Refresh the charger before retrying."
            : ""),
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <form className="panel my-3" onSubmit={submit}>
      <fieldset disabled={busy} className="d-grid gap-3">
        {asset ? (
          <label>
            Manage charger
            <select
              className="form-select"
              value={action}
              onChange={(e) => {
                choose(e.target.value);
                setError("");
              }}
            >
              <option value="">Choose an action</option>
              {["correct", "replace", "decommission"].map((a) => (
                <option value={a} key={a}>
                  {labels[a]}
                </option>
              ))}
            </select>
          </label>
        ) : (
          <label>
            Completed installation request ID
            <input
              className="form-control"
              name="requestId"
              required
              pattern="[1-9][0-9]*"
              inputMode="numeric"
            />
          </label>
        )}
        {action && (
          <div key={action} className="d-grid gap-2">
            {["correct", "replace"].includes(action) &&
              Object.entries({
                manufacturer: "Manufacturer",
                model: "Model",
                serialNumber: "Serial number",
              }).map(([key, title]) => (
                <label key={key}>
                  {title}
                  <input
                    className="form-control"
                    name={key}
                    required
                    maxLength={key === "serialNumber" ? 128 : 100}
                    defaultValue={action === "correct" ? asset[key] : ""}
                  />
                </label>
              ))}
            {asset && (
              <label>
                Reason for this change
                <textarea
                  required
                  maxLength={500}
                  className="form-control"
                  name="reason"
                />
              </label>
            )}
            {["replace", "decommission"].includes(action) && (
              <label>
                <input type="checkbox" required /> I confirm that charger #
                {asset.id} should be taken out of service.
              </label>
            )}
            {error && <ErrorState>{error}</ErrorState>}
            <div>
              <button className="btn btn-success">
                {busy ? "Saving…" : labels[action]}
              </button>
            </div>
          </div>
        )}
      </fieldset>
    </form>
  );
}
