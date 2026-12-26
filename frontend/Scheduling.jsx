import React, { useState, useEffect } from "react";

function usePage(api, path, size = 10) {
  const [page, go] = useState(0),
    [version, reload] = useState(0),
    [data, setData] = useState(null),
    [error, fail] = useState("");
  function refresh() {
    reload((v) => v + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    setData(null);
    fail("");
    const url =
      path +
      (path.includes("?") ? "&" : "?") +
      new URLSearchParams({ page, size });
    api(url, { signal: controller.signal })
      .then((result) => {
        if (controller.signal.aborted) return;
        const last = Math.max(0, result.page.totalPages - 1);
        if (page > last) go(last);
        else setData(result);
      })
      .catch((e) => {
        if (!controller.signal.aborted) fail(e.message);
      });
    return () => controller.abort();
  }, [api, path, page, version, size]);
  const controls = error ? (
    <div className="alert alert-danger" role="alert">
      {error}{" "}
      <button type="button" className="btn" onClick={refresh}>
        Retry
      </button>
    </div>
  ) : !data ? (
    <p role="status">Loading…</p>
  ) : data.page.totalPages > 1 ? (
    <nav aria-label="Schedule pages" className="my-3 d-flex align-items-center gap-2 flex-wrap">
      <button
        type="button"
        className="btn btn-outline-secondary"
        disabled={!page}
        onClick={() => go(page - 1)}
      >
        Previous
      </button>
      {page + 1} / {data.page.totalPages}
      <button
        type="button"
        className="btn btn-outline-secondary"
        disabled={page + 1 >= data.page.totalPages}
        onClick={() => go(page + 1)}
      >
        Next
      </button>
    </nav>
  ) : null;
  return { rows: data?.content, controls, refresh };
}

function useChange(api, refresh) {
  const [busy, setBusy] = useState(false),
    [error, fail] = useState(""),
    [notice, show] = useState("");
  async function change(path, method, body, message) {
    setBusy(true);
    fail("");
    show("");
    try {
      await api(path, { method, body });
      show(message);
      refresh(message);
      return true;
    } catch (e) {
      fail(e.message);
      return false;
    } finally {
      setBusy(false);
    }
  }
  return {
    change,
    busy,
    feedback: error ? (
      <div role="alert" className="alert alert-danger mt-3">
        {error}
      </div>
    ) : notice ? (
      <p role="status" className="text-success mt-3">
        {notice}
      </p>
    ) : null,
  };
}

export function Technicians({ api }) {
  const { rows, controls, refresh } = usePage(api, "technicians");
  const { busy, change, feedback } = useChange(api, refresh);
  async function register(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const body = Object.fromEntries(new FormData(form));
    body.displayName = body.displayName.trim();
    if (await change("technicians", "POST", body, "Technician registered."))
      form.reset();
  }
  return (
    <>
      <form className="panel" onSubmit={register}>
        <fieldset disabled={busy} className="row g-3 align-items-end">
          <legend className="h5 fw-bold">Add technician</legend>
          <label className="col-sm">
            Name
            <input
              className="form-control"
              name="displayName"
              required
              pattern=".*\S.*"
              maxLength={100}
            />
          </label>
          <label className="col-sm">
            Employee code
            <input
              className="form-control"
              name="employeeCode"
              required
              pattern="[A-Za-z0-9._\-]+"
              title="Use letters, numbers, dots, underscores or hyphens"
              maxLength={40}
            />
          </label>
          <div className="col-sm-auto">
            <button className="btn btn-success">Add technician</button>
          </div>
        </fieldset>
      </form>
      {feedback}
      {rows?.length === 0 && (
        <p className="mt-4">Add your first technician to assign visits.</p>
      )}
      {rows?.map((t) => (
        <article
          key={t.technicianId}
          className="panel d-flex gap-3 flex-wrap align-items-center"
        >
          <div className="me-auto">
            <h2 className="h5 fw-bold">{t.displayName}</h2>
            {t.employeeCode} · {t.active ? "Active" : "Inactive"}
          </div>
          <button
            disabled={busy}
            className="btn btn-outline-secondary"
            onClick={() => {
              if (
                t.active &&
                !window.confirm("Deactivate " + t.displayName + "?")
              )
                return;
              change(
                "technicians/" + t.technicianId + "/status",
                "PATCH",
                { active: !t.active },
                t.displayName + (t.active ? " deactivated." : " activated."),
              );
            }}
          >
            {t.active ? "Deactivate" : "Activate"}
          </button>
        </article>
      ))}
      {controls}
    </>
  );
}

function Picker({ api, current, assign }) {
  const { rows, controls } = usePage(api, "technicians", 50);
  const choices = rows?.filter((t) => t.active && t.technicianId !== current);
  return (
    <div className="my-3">
      {controls}
      {choices?.length === 0 ? (
        <p>
          No other active technicians on this page.{" "}
          <a href="#company-technicians">Manage team</a>
        </p>
      ) : (
        choices && (
          <form
            className="d-flex gap-2 flex-wrap align-items-end"
            onSubmit={(e) => {
              e.preventDefault();
              assign(Number(new FormData(e.currentTarget).get("technician")));
            }}
          >
            <label className="flex-grow-1">
              Active technician
              <select
                className="form-select"
                name="technician"
                required
                defaultValue=""
              >
                <option value="">Choose technician</option>
                {choices.map((t) => (
                  <option key={t.technicianId} value={t.technicianId}>
                    {t.displayName} · {t.employeeCode}
                  </option>
                ))}
              </select>
            </label>
            <button className="btn btn-success">
              {current ? "Reassign" : "Assign"}
            </button>
          </form>
        )
      )}
    </div>
  );
}

function localTime(date) {
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000)
    .toISOString()
    .slice(0, 16);
}
function Visit({ api, item, refresh }) {
  const { startsAt, endsAt, technicianId, technicianName } = item.schedule;
  const [mode, setMode] = useState("");
  const { busy, change, feedback } = useChange(api, refresh);
  const base = "installation-requests/" + item.requestId;
  const path = base + "/technician";
  function reschedule(e) {
    e.preventDefault();
    const fields = new FormData(e.currentTarget);
    const start = new Date(fields.get("start")),
      end = new Date(fields.get("end"));
    if (!(start > Date.now() && end > start))
      return window.alert("Choose a future start and a later end.");
    change(
      base + "/schedule",
      "PUT",
      { startsAt: start.toISOString(), endsAt: end.toISOString() },
      "Visit rescheduled for " + start.toLocaleString() + ".",
    );
  }
  return (
    <article className="panel">
      <a href={"#company-requests/"+item.requestId}>View installation #{item.requestId} →</a>
      <h2 className="h5 fw-bold mt-2">
        {new Date(startsAt).toLocaleString()} –{" "}
        {new Date(endsAt).toLocaleString()}
      </h2>
      <p>
        {item.installationAddress}, {item.city} · {item.chargerType}
      </p>
      <p>
        Technician · <strong>{technicianName || "Unassigned"}</strong>
      </p>
      {item.status === "SCHEDULED" && Date.parse(startsAt) > Date.now() && (
        <fieldset disabled={busy}>
          <div className="d-flex flex-wrap gap-2">
            <button
              className="btn btn-outline-success"
              onClick={() => setMode(mode === "team" ? "" : "team")}
            >
              {mode === "team"
                ? "Cancel"
                : technicianId
                  ? "Change technician"
                  : "Assign technician"}
            </button>
            <button
              className="btn btn-outline-secondary"
              onClick={() => setMode(mode === "time" ? "" : "time")}
            >
              {mode === "time" ? "Cancel" : "Reschedule"}
            </button>
            {technicianId && (
              <button
                className="btn btn-link text-danger"
                onClick={() => {
                  if (
                    window.confirm(
                      "Remove " +
                        technicianName +
                        " from visit #" +
                        item.requestId +
                        "?",
                    )
                  )
                    change(path, "DELETE", undefined, "Assignment removed.");
                }}
              >
                Unassign
              </button>
            )}
          </div>
          {mode === "team" && (
            <Picker
              api={api}
              current={technicianId}
              assign={(id) =>
                change(path, "PUT", { technicianId: id }, "Assignment saved.")
              }
            />
          )}
          {mode === "time" && (
            <form
              className="row g-3 align-items-end mt-1"
              onSubmit={reschedule}
            >
              {["start", "end"].map((name, i) => (
                <label key={name} className="col-md">
                  {i ? "Ends" : "Starts"}
                  <input
                    className="form-control"
                    required
                    name={name}
                    type="datetime-local"
                    defaultValue={localTime(new Date(i ? endsAt : startsAt))}
                  />
                </label>
              ))}
              <div className="col-md-auto">
                <button className="btn btn-success">Save visit</button>
              </div>
            </form>
          )}
        </fieldset>
      )}
      {feedback}
    </article>
  );
}

function shift(day, n) {
  const date = new Date(day + "T00:00");
  date.setDate(date.getDate() + n);
  return date;
}
function Week({ api, day }) {
  const params = new URLSearchParams({
    from: shift(day, 0).toISOString(),
    to: shift(day, 7).toISOString(),
  });
  const { rows, controls, refresh } = usePage(
    api,
    "installation-requests/calendar?" + params,
  );
  const [notice, show] = useState("");
  return (
    <>
      <p className="mt-3">
        {shift(day, 0).toLocaleDateString()} –{" "}
        {shift(day, 6).toLocaleDateString()} ·{" "}
        {Intl.DateTimeFormat().resolvedOptions().timeZone}
      </p>
      {notice && (
        <p role="status" className="alert alert-success">
          {notice}
        </p>
      )}
      {rows?.length === 0 && (
        <p className="panel">No visits for these seven days.</p>
      )}
      {rows?.map((item) => (
        <Visit
          key={item.requestId}
          api={api}
          item={item}
          refresh={(message) => {
            show("#" + item.requestId + " · " + message);
            refresh();
          }}
        />
      ))}
      {controls}
    </>
  );
}
export function Calendar({ api }) {
  const today = () => localTime(new Date()).slice(0, 10);
  const [day, setDay] = useState(today);
  function move(n) {
    setDay(localTime(shift(day, n)).slice(0, 10));
  }
  return (
    <>
      <div className="d-flex gap-2 align-items-end flex-wrap">
        <label>
          Week starting
          <input
            className="form-control"
            type="date"
            value={day}
            onChange={(e) => {
              if (e.target.value) setDay(e.target.value);
            }}
          />
        </label>
        <button className="btn btn-outline-secondary" onClick={() => move(-7)}>
          Previous week
        </button>
        <button className="btn btn-success" onClick={() => setDay(today())}>
          Today
        </button>
        <button className="btn btn-outline-secondary" onClick={() => move(7)}>
          Next week
        </button>
      </div>
      <Week key={day} api={api} day={day} />
    </>
  );
}
