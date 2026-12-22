import React, { useState, useEffect } from "react";

export function PasswordForm({ api, email }) {
  const [busy, setBusy] = useState(false);
  const [error, fail] = useState("");
  const [saved, notify] = useState(false);
  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const { currentPassword, newPassword, confirmation } = Object.fromEntries(
      new FormData(form),
    );
    if (!newPassword.trim())
      return fail("Choose a password containing more than spaces.");
    if (currentPassword === newPassword)
      return fail("Choose a password different from your current one.");
    if (newPassword !== confirmation)
      return fail("The new passwords do not match.");
    setBusy(true);
    fail("");
    notify(false);
    try {
      await api("me/password", {
        method: "PATCH",
        body: { currentPassword, newPassword },
      });
      form.reset();
      notify(true);
    } catch (e) {
      fail(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <form
      className="panel"
      onSubmit={submit}
      onChange={() => {
        notify(false);
        fail("");
      }}
    >
      <h2 className="h5 fw-bold">Change password</h2>
      <p>
        Use 8–128 characters and choose a different password from your current
        one.
      </p>
      <input type="hidden" autoComplete="username" value={email} />
      <fieldset disabled={busy} className="row g-3">
        {[
          ["currentPassword", "Current password"],
          ["newPassword", "New password"],
          ["confirmation", "Confirm new password"],
        ].map(([name, title]) => (
          <label className="col-lg-4" key={name}>
            {title}
            <input
              className="form-control"
              required
              type="password"
              name={name}
              minLength={name === "currentPassword" ? 1 : 8}
              maxLength={128}
              autoComplete={
                name === "currentPassword" ? "current-password" : "new-password"
              }
            />
          </label>
        ))}
      </fieldset>
      <button disabled={busy} className="btn btn-outline-success mt-3">
        {busy ? "Updating…" : "Update password"}
      </button>
      {error && (
        <p className="text-danger mt-2" role="alert">
          {error}
        </p>
      )}
      {saved && (
        <p className="text-success mt-2" role="status">
          Password updated.
        </p>
      )}
    </form>
  );
}

const fields = [
  ["firstName", "First name", 100, true],
  ["lastName", "Last name"],
  ["phoneNumber", "Phone number", 20, true],
  ["address", "Street address", 500],
  ["city", "City"],
  ["state", "State"],
  ["country", "Country"],
  ["postalCode", "Postal code", 20],
];
export function CustomerProfile({ api }) {
  const [me, setMe] = useState(null),
    [version, retry] = useState(0);
  const [error, fail] = useState(""),
    [busy, setBusy] = useState(false),
    [saved, notify] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    fail("");
    api("me", { signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setMe(data);
      })
      .catch((e) => {
        if (!controller.signal.aborted) fail(e.message);
      });
    return () => controller.abort();
  }, [api, version]);
  async function save(e) {
    e.preventDefault();
    const body = Object.fromEntries(new FormData(e.currentTarget));
    for (const key of Object.keys(body)) body[key] = body[key].trim();
    if (!body.firstName || !body.phoneNumber)
      return fail("Enter your first name and phone number.");
    setBusy(true);
    fail("");
    notify(false);
    try {
      setMe(await api("me", { method: "PUT", body }));
      notify(true);
    } catch (e) {
      fail(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="portal">
      <h1>My profile</h1>
      {!me ? (
        error ? (
          <div role="alert">
            {error}{" "}
            <button
              className="btn btn-outline-secondary"
              onClick={() => retry((n) => n + 1)}
            >
              Retry
            </button>
          </div>
        ) : (
          <p role="status">Loading profile…</p>
        )
      ) : (
        <>
          <form
            key={JSON.stringify(me)}
            className="panel"
            onSubmit={save}
            onChange={() => {
              notify(false);
              fail("");
            }}
          >
            <h2 className="h5 fw-bold">Contact and address</h2>
            <p className="text-break">
              {me.email} ·{" "}
              {me.emailVerified ? "Email verified" : "Email unverified"}
            </p>
            <p>
              {me.phoneVerified
                ? "Phone verified. Changing your number clears verification."
                : "Phone unverified"}
            </p>
            <fieldset className="row g-3" disabled={busy}>
              {fields.map(([name, label, max = 100, required = false]) => (
                <label key={name} className="col-md-6">
                  {label}
                  {required ? " (required)" : ""}
                  <input
                    className="form-control"
                    name={name}
                    type={name === "phoneNumber" ? "tel" : "text"}
                    maxLength={max}
                    required={required}
                    defaultValue={me[name] ?? ""}
                  />
                </label>
              ))}
            </fieldset>
            <button className="btn btn-success mt-3" disabled={busy}>
              {busy ? "Saving…" : "Save profile"}
            </button>
            {error && (
              <p className="text-danger mt-2" role="alert">
                {error}
              </p>
            )}
            {saved && (
              <p className="text-success mt-2" role="status">
                Profile saved.
              </p>
            )}
          </form>
          <PasswordForm api={api} email={me.email} />
        </>
      )}
    </main>
  );
}
