import React, { useState } from "react";
import {
  PageHeader,
  ErrorState,
  LoadingState,
  EmptyState,
} from "../../components/UI";
import { useResource } from "./supportApi";
import { Summary } from "./TicketList";
import TicketActions from "./TicketActions";
import TicketConversation from "./TicketConversation";
import TicketHistory from "./TicketHistory";

function Activity({ api, path, revision, title, Entry }) {
  const [page, go] = useState(0);
  const { data, error, refresh } = useResource(
    api,
    path + "?size=20&page=" + page,
    revision,
  );
  return (
    <section className="panel mb-3">
      <h2 className="h5">{title}</h2>
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !data ? (
        <LoadingState>Loading entries…</LoadingState>
      ) : data.length ? (
        data.map((entry) => <Entry key={entry.id} entry={entry} />)
      ) : (
        <EmptyState>
          {page ? "No further entries." : "No entries yet."}
        </EmptyState>
      )}
      {(page > 0 || data?.length === 20) && (
        <nav
          className="d-flex gap-2 align-items-center"
          aria-label={title + " pages"}
        >
          <button
            className="btn btn-outline-secondary"
            disabled={!page}
            onClick={() => go(page - 1)}
          >
            Earlier
          </button>
          Page {page + 1}
          <button
            className="btn btn-outline-secondary"
            disabled={data?.length !== 20}
            onClick={() => go(page + 1)}
          >
            Later
          </button>
        </nav>
      )}
    </section>
  );
}

export default function TicketDetails({ api, role, id }) {
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [revision, update] = useState(0);
  const path = "tickets/" + id;
  const { data: ticket, error, refresh } = useResource(api, path, revision);
  function reload(message) {
    setNotice(message);
    update((n) => n + 1);
  }
  return (
    <>
      <div className="d-flex justify-content-between align-items-center gap-2">
        <PageHeader>Ticket #{id}</PageHeader>
        <button
          disabled={busy}
          className="btn btn-outline-success"
          onClick={() => reload("")}
        >
          Refresh
        </button>
      </div>
      {notice && (
        <div role="status" className="alert alert-success">
          {notice}
        </div>
      )}
      {error ? (
        <ErrorState retry={refresh}>{error.message}</ErrorState>
      ) : !ticket ? (
        <LoadingState>Loading ticket…</LoadingState>
      ) : (
        <>
          <article className="panel">
            <h2 className="h4">{ticket.subject}</h2>
            <Summary ticket={ticket} role={role} />
            <p className="support-text mt-3">{ticket.description}</p>
          </article>
          <TicketActions
            api={api}
            ticket={ticket}
            role={role}
            busy={busy}
            setBusy={setBusy}
            onSaved={reload}
          />
        </>
      )}
      {!error && (
        <>
          <Activity
            title="Conversation"
            api={api}
            revision={revision}
            path={path + "/messages"}
            Entry={TicketConversation}
          />
          <Activity
            title="Ticket history"
            api={api}
            revision={revision}
            path={path + "/history"}
            Entry={TicketHistory}
          />
        </>
      )}
    </>
  );
}
