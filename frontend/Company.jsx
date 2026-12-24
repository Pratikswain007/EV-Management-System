import {
  PageHeader,
  LoadingState,
  EmptyState,
  ErrorState,
} from "./components/UI";
import { Badge, Summary } from "./InstallationTimeline";
import { PasswordForm } from "./Account";
import { Calendar, Technicians } from "./Scheduling";
import React, { useEffect, useState } from "react";
import Actions from "./Actions";
const fields = [
  ["phoneNumber", "Phone", 20],
  ["contactPersonName", "Contact person", 150],
  ["website", "Website", 255],
  ["address", "Address", 500],
  ["city", "City"],
  ["state", "State"],
  ["country", "Country"],
  ["postalCode", "Postal code", 20],
  ["description", "Description", 16000],
];
export default function Company({ route, api }) {
  const profile = route === "#company-profile";
  const scheduleView =
    route === "#company-calendar" || route === "#company-technicians";
  const [me, setMe] = useState(null),
    [list, setList] = useState(null),
    [page, setPage] = useState(0),
    [version, setVersion] = useState(0),
    [error, setError] = useState(""),
    [saving, save] = useState(false),
    [saved, notify] = useState(false);
  function refresh() {
    setVersion((v) => v + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    const options = { signal: controller.signal };
    setError("");
    setList(null);
    async function load() {
      try {
        const user = await api("me", options);
        if (options.signal.aborted) return;
        setMe(user);
        if (
          !profile &&
          !scheduleView &&
          user.verificationStatus === "VERIFIED"
        ) {
          const result = await api(
            "installation-requests?page=" + page + "&size=10",
            options,
          );
          if (!options.signal.aborted) setList(result);
        }
      } catch (e) {
        if (!options.signal.aborted) setError(e.message);
      }
    }
    load();
    return () => controller.abort();
  }, [api, page, version, profile, scheduleView]);
  async function update(e) {
    e.preventDefault();
    const body = Object.fromEntries(new FormData(e.currentTarget));
    save(true);
    setError("");
    notify(false);
    try {
      setMe(await api("me", { method: "PUT", body }));
      notify(true);
    } catch (e) {
      setError(e.message);
    } finally {
      save(false);
    }
  }
  return (
    <main className="portal">
      <small>
        {me?.companyName} · {me?.verificationStatus}
      </small>
      <PageHeader>
        {profile
          ? "Company profile"
          : scheduleView
            ? route === "#company-calendar"
              ? "Installation calendar"
              : "Technicians"
            : "Installation requests"}
      </PageHeader>
      {error && (
        <ErrorState retry={!me || !profile ? refresh : undefined}>
          {error}
        </ErrorState>
      )}
      {!me && !error && <LoadingState>Loading profile…</LoadingState>}
      {me &&
        (scheduleView && me.verificationStatus === "VERIFIED" ? (
          route === "#company-calendar" ? (
            <Calendar api={api} />
          ) : (
            <Technicians api={api} />
          )
        ) : profile ? (
          <>
            <form
              className="panel"
              onSubmit={update}
              onChange={() => notify(false)}
            >
              <p>{me.email}</p>
              <div className="row g-3">
                <fieldset disabled={saving} className="row g-3 m-0 p-0">
                  {fields.map(([name, label, max = 100]) => {
                    const Field = name === "description" ? "textarea" : "input";
                    return (
                      <label className="col-md-6" key={name}>
                        {label}
                        <Field
                          className="form-control"
                          name={name}
                          defaultValue={me[name] ?? ""}
                          required={name === "phoneNumber"}
                          maxLength={max}
                        />
                      </label>
                    );
                  })}
                </fieldset>
              </div>
              <button disabled={saving} className="btn btn-success mt-3">
                Save profile
              </button>
              {saved && <p role="status">Profile saved.</p>}
            </form>
            <PasswordForm api={api} email={me.email} />
          </>
        ) : (
          <>
            <button className="btn btn-outline-success" onClick={refresh}>
              Refresh
            </button>
            {me.verificationStatus !== "VERIFIED" ? (
              <p className="panel">
                Company verification is required to manage requests.{" "}
                <a href="#company-profile">Review your profile</a>
              </p>
            ) : (
              !list && !error && <LoadingState>Loading requests…</LoadingState>
            )}
            {list && (
              <>
                <Summary api={api} total={list.page.totalElements} />
                {!list.content.length && (
                  <EmptyState>
                    New customer requests will appear here.
                  </EmptyState>
                )}
                {list.content.map((item) => (
                  <article className="panel" key={item.requestId}>
                    <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
                      <Badge status={item.status} />
                      <a href={"#company-requests/" + item.requestId}>
                        View installation →
                      </a>
                    </div>
                    <h2 className="h5 fw-bold">
                      #{item.requestId} · {item.chargerType} charger
                    </h2>
                    <p>
                      {[
                        item.installationAddress,
                        item.city,
                        item.state,
                        item.postalCode,
                        item.country,
                      ].join(", ")}
                    </p>
                    <p>{item.additionalNotes}</p>
                    {item.quotation && (
                      <strong>
                        {item.quotation.currency} {item.quotation.total} ·{" "}
                        {item.quotation.status}
                      </strong>
                    )}
                    {item.schedule && (
                      <p>
                        Visit ·{" "}
                        {new Date(item.schedule.startsAt).toLocaleString()} –{" "}
                        {new Date(item.schedule.endsAt).toLocaleString()}
                        <br />
                        Technician ·{" "}
                        {item.schedule.technicianName || "Unassigned"}
                      </p>
                    )}
                    <Actions company item={item} api={api} refresh={refresh} />
                  </article>
                ))}
                {(page > 0 || list.page.totalPages > 1) && (
                  <nav className="mt-3">
                    <button
                      className="btn"
                      disabled={!page}
                      onClick={() => setPage(page - 1)}
                    >
                      Previous
                    </button>
                    {page + 1} / {list.page.totalPages}
                    <button
                      className="btn"
                      disabled={page + 1 >= list.page.totalPages}
                      onClick={() => setPage(page + 1)}
                    >
                      Next
                    </button>
                  </nav>
                )}
              </>
            )}
          </>
        ))}
    </main>
  );
}
