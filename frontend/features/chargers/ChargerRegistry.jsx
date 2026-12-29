import React, { useEffect, useState } from "react";
import {
  PageHeader,
  LoadingState,
  ErrorState,
  EmptyState,
} from "../../components/UI";
import { useResource } from "../support/supportApi";
import ChargerForm from "./ChargerForm";

function History({ api, path, revision }) {
  const { data, error, refresh } = useResource(
    api,
    path + "/history",
    revision,
  );
  return (
    <section className="panel mt-3">
      <h2>Charger history</h2>
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState />
      ) : !data.length ? (
        <EmptyState>No history recorded.</EmptyState>
      ) : (
        <ol>
          {data.map((entry, index) => (
            <li key={index} className="mb-3">
              <strong>{entry.event.replaceAll("_", " ")}</strong> ·{" "}
              {new Date(entry.at).toLocaleString()} · {entry.actor}
              <div>
                {entry.manufacturer} {entry.model} · {entry.serialNumber}
              </div>
              {entry.reason}
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

function Details({ api, id, role, root }) {
  const path = "chargers/" + id;
  const [revision, reload] = useState(0);
  const [notice, notify] = useState("");
  const { data, error, refresh } = useResource(api, path, revision);
  return (
    <>
      <a href={root}>← Installed chargers</a>
      <PageHeader>Charger #{id}</PageHeader>
      {notice && (
        <div className="alert alert-success" role="status">
          {notice}
        </div>
      )}
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState />
      ) : (
        <>
          <section className="panel">
            <h2>
              {data.manufacturer} {data.model}
            </h2>
            <p>Serial number · {data.serialNumber}</p>
            <p>
              {data.status} · Installed{" "}
              {new Date(data.installedAt).toLocaleString()}
            </p>
            <p>{data.location}</p>
            <p>
              Installation #{data.requestId} · Report #{data.reportId}
            </p>
            <p><a href={root.replace("chargers","warranties")}>View warranties</a>
            {role !== "customer" && data.status === "ACTIVE" && <a className="ms-3" href={root.replace("chargers","warranties")+"/register/"+id}>Register coverage</a>}</p>
            {data.predecessorId && (
              <p>
                <a href={root + "/" + data.predecessorId}>
                  Previous charger #{data.predecessorId}
                </a>
              </p>
            )}
            <button
              className="btn btn-outline-secondary"
              onClick={() => reload((n) => n + 1)}
            >
              Refresh details and history
            </button>
          </section>
          {role === "admin" && data.status === "ACTIVE" && (
            <ChargerForm
              api={api}
              asset={data}
              onSaved={(result) => {
                if (result.id !== data.id)
                  location.hash = root + "/" + result.id;
                else {
                  notify("Charger updated.");
                  reload((n) => n + 1);
                }
              }}
            />
          )}
          <History api={api} path={path} revision={revision} />
        </>
      )}
    </>
  );
}

function List({ api, root, role }) {
  const [serial, filter] = useState("");
  const [page, go] = useState(0);
  const [end, setEnd] = useState(null);
  const query = new URLSearchParams({ page, size: 20 });
  if (serial) query.set("serialNumber", serial);
  const { data, error, refresh } = useResource(api, "chargers?" + query);
  useEffect(() => {
    if (page && data?.length === 0) {
      setEnd(page - 1);
      go(page - 1);
    }
  }, [data, page]);
  return (
    <>
      <PageHeader>Installed chargers</PageHeader>
      <form
        className="panel d-flex gap-2 align-items-end"
        onSubmit={(e) => {
          e.preventDefault();
          filter(new FormData(e.currentTarget).get("serial").trim());
          go(0);
          setEnd(null);
          refresh();
        }}
      >
        <label>
          Exact serial number
          <input
            className="form-control"
            name="serial"
            placeholder="All chargers"
          />
        </label>
        <button className="btn btn-success">Search</button>
      </form>
      {role === "admin" && (
        <ChargerForm
          api={api}
          onSaved={(result) => {
            location.hash = root + "/" + result.id;
          }}
        />
      )}
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState />
      ) : !data.length ? (
        <EmptyState>
          {serial ? "No matching serial number." : "No installed chargers yet."}
        </EmptyState>
      ) : (
        data.map((row) => (
          <article className="panel my-2" key={row.id}>
            <h2 className="h5">
              <a href={root + "/" + row.id}>
                {row.manufacturer} {row.model} · #{row.id}
              </a>
            </h2>
            {row.serialNumber} · {row.status}
            <div>{row.location}</div>
          </article>
        ))
      )}
      <nav
        aria-label="Charger pages"
        className="d-flex align-items-center gap-2"
      >
        <button
          className="btn btn-outline-secondary"
          disabled={!page}
          onClick={() => go(page - 1)}
        >
          Previous
        </button>
        Page {page + 1}
        <button
          className="btn btn-outline-secondary"
          disabled={data?.length !== 20 || end === page}
          onClick={() => go(page + 1)}
        >
          Next
        </button>
      </nav>
    </>
  );
}

export default function ChargerRegistry({ api, role, route }) {
  const [root, id] = route.split("/");
  return (
    <main className="portal text-break">
      {id ? (
        <Details {...{ api, id, root, role }} />
      ) : (
        <List {...{ api, root, role }} />
      )}
    </main>
  );
}
