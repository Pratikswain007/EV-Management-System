import React, { useState, useEffect } from "react";
import Timeline, { Badge, date } from "./InstallationTimeline";
import Execution from "./InstallationExecution";
import Actions from "./Actions";
import Report from "./Report";
export default function RequestDetails({ api, route }) {
  const company = route.startsWith("#company-");
  const id = route.split("/")[1];
  const [item, setItem] = useState(null),
    [error, fail] = useState(""),
    [notice, show] = useState(""),
    [version, reload] = useState(0);
  function refresh() {
    show("");
    reload((v) => v + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    setItem(null);
    fail("");
    api("installation-requests/" + id, { signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setItem(data);
      })
      .catch((e) => {
        if (!controller.signal.aborted) fail(e.message);
      });
    return () => controller.abort();
  }, [api, id, version]);
  const q = item?.quotation,
    visit = item?.schedule;
  return (
    <main className="portal">
      <div className="d-flex justify-content-between align-items-center mb-3">
        <a href={company ? "#company-requests" : "#requests"}>← All requests</a>
        <button className="btn btn-outline-secondary" onClick={refresh}>
          Refresh
        </button>
      </div>
      <h1>Installation #{id}</h1>
      {notice && (
        <div role="status" className="alert alert-success">
          {notice}
        </div>
      )}
      {error ? (
        <div role="alert" className="alert alert-danger">
          {error}
        </div>
      ) : !item ? (
        <p role="status">Loading request…</p>
      ) : (
        <>
          <section className="panel">
            <Badge status={item.status} />
            <h2 className="h4 fw-bold mt-3">{item.companyName}</h2>
            <p>
              {item.chargerType} charger ·{" "}
              {[
                item.installationAddress,
                item.city,
                item.state,
                item.postalCode,
                item.country,
              ]
                .filter(Boolean)
                .join(", ")}
            </p>
            {item.preferredInstallationDate && (
              <p>Preferred date · {item.preferredInstallationDate}</p>
            )}
            {item.additionalNotes && <p>{item.additionalNotes}</p>}
            {item.cancellationReason && (
              <p>Cancellation reason · {item.cancellationReason}</p>
            )}
            {visit && (
              <div className="bg-light rounded-3 p-3 mb-3">
                <strong>Scheduled visit</strong>
                <div>
                  {date(visit.startsAt)} – {date(visit.endsAt)}
                </div>
                Technician · {visit.technicianName || "Unassigned"}
              </div>
            )}
            {q && (
              <h3 className="h5">
                Quotation · {q.currency} {q.total} · {q.status}
              </h3>
            )}
            <Actions
              key={version}
              api={api}
              item={item}
              company={company}
              refresh={refresh}
            />
            {company && (
              <Execution
                key={item.status}
                api={api}
                item={item}
                onSuccess={(updated, message) => {
                  setItem(updated);
                  show(message);
                }}
              />
            )}
          </section>
          <section className="panel">
            <h2 className="h5 fw-bold">Installation progress</h2>
            <Timeline item={item} />
          </section>
          {item.status === "COMPLETED" && <Report api={api} company={company} id={id} />}
        </>
      )}
    </main>
  );
}
