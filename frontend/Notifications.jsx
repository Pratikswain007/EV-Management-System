import React, { useEffect, useState } from "react";
import { Bell, CheckCheck } from "lucide-react";
import { EmptyState, ErrorState, LoadingState, PageHeader } from "./components/UI";
import { date } from "./InstallationTimeline";

export function inboxRoute(role) {
  return "#" + (role === "customer" ? "" : role + "-") + "notifications";
}

const refreshEvent = "evms:notifications-changed";

export function InboxBell({ api, role, route, close }) {
  const [count, setCount] = useState(null);
  useEffect(() => {
    let controller;
    async function update() {
      controller?.abort();
      controller = new AbortController();
      const { signal } = controller;
      try {
        const result = await api("notifications/unread-count", { signal });
        if (!signal.aborted) setCount(result.count);
      } catch {
        if (!signal.aborted) setCount(null);
      }
    }
    update();
    window.addEventListener(refreshEvent, update);
    window.addEventListener("focus", update);
    return () => {
      controller.abort();
      window.removeEventListener(refreshEvent, update);
      window.removeEventListener("focus", update);
    };
  }, [api]);
  return (
    <a className="inbox-bell" href={inboxRoute(role)} onClick={close}
      aria-current={route === inboxRoute(role) ? "page" : undefined}
      aria-label={count == null ? "Notifications" : "Notifications, " + count + " unread"}>
      <Bell size={20} aria-hidden="true" />
      {count > 0 && <span>{count > 99 ? "99+" : count}</span>}
    </a>
  );
}

const size = 20;
export default function Notifications({ api, role }) {
  const warranties = inboxRoute(role).replace("notifications", "warranties");
  const sections = { WARRANTY: "/", WARRANTY_REQUEST: "/requests/", WARRANTY_CLAIM: "/claims/" };
  const [page, setPage] = useState(0);
  const [unread, setUnread] = useState(false);
  const [items, setItems] = useState(null);
  const [hasNext, setHasNext] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [version, reload] = useState(0);

  function refresh() {
    reload(v => v + 1);
    window.dispatchEvent(new Event(refreshEvent));
  }

  useEffect(() => {
    const controller = new AbortController();
    const query = new URLSearchParams({ page, size, unreadOnly: unread });
    setItems(null);
    setError("");
    api("notifications?" + query, { signal: controller.signal })
      .then(async rows => {
        if (controller.signal.aborted) return;
        if (!Array.isArray(rows)) throw new Error("Unable to load notifications.");
        // A one-item page makes its page number equal to the row offset.
        const next = rows.length === size && await api(
          "notifications?" + new URLSearchParams({ page: (page + 1) * size, size: 1, unreadOnly: unread }),
          { signal: controller.signal },
        );
        if (controller.signal.aborted) return;
        setHasNext(next.length > 0);
        if (!rows.length && page > 0) setPage(page - 1);
        else setItems(rows);
      })
      .catch(e => {
        if (!controller.signal.aborted) setError(e.message);
      });
    return () => controller.abort();
  }, [api, page, unread, version]);

  async function markRead(id) {
    setBusy(true);
    setError("");
    try {
      await api(id ? "notifications/" + id + "/read" : "notifications/read-all",
        { method: "PATCH" });
      if (!id) setPage(0);
      refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="portal">
      <div className="dashboard-heading">
        <PageHeader>Notifications</PageHeader>
        <button className="btn btn-outline-success" disabled={busy} onClick={refresh}>Refresh</button>
      </div>
      <div className="d-flex flex-wrap align-items-center gap-3 mt-3">
        <div className="btn-group" role="group" aria-label="Filter notifications">
          {[false, true].map(value => (
            <button key={String(value)} disabled={busy} aria-pressed={unread === value}
              className={unread === value ? "btn btn-success" : "btn btn-outline-success"}
              onClick={() => { setUnread(value); setPage(0); }}>
              {value ? "Unread" : "All"}
            </button>
          ))}
        </div>
        <button className="btn ms-auto" disabled={busy || !items?.length} onClick={() => markRead()}>
          <CheckCheck size={18} aria-hidden="true" /> Mark all as read
        </button>
      </div>
      {error && <ErrorState retry={items ? undefined : refresh}>{error}</ErrorState>}
      {!items && !error && <LoadingState>Loading notifications…</LoadingState>}
      {items?.length === 0 && <EmptyState>{unread ? "You’re all caught up." : "No notifications yet."}</EmptyState>}
      {items?.map(item => (
        <article key={item.id} className={"panel inbox-row" + (item.read ? "" : " unread")}>
          <div>
            <time className="text-secondary small" dateTime={item.createdAt}>{date(item.createdAt)}</time>
            <h2 className="h5 fw-bold mt-2">{item.title}</h2>
            <p className="mb-0">{item.message}</p>
            {Object.hasOwn(sections, item.referenceType) && (
              <a href={warranties + sections[item.referenceType] + item.referenceId}>
                View {item.referenceType.toLowerCase().replaceAll("_", " ")} #{item.referenceId}
              </a>
            )}
          </div>
          {item.read ? <span className="text-secondary">Read</span> :
            <button className="btn btn-outline-success" disabled={busy} onClick={() => markRead(item.id)}>
              Mark as read
            </button>}
        </article>
      ))}
      {items && (page > 0 || hasNext) && (
        <nav aria-label="Notification pages" className="d-flex gap-2 align-items-center mt-3">
          <button className="btn" disabled={busy || !page} onClick={() => setPage(page - 1)}>Previous</button>
          Page {page + 1}
          <button className="btn" disabled={busy || !hasNext} onClick={() => setPage(page + 1)}>Next</button>
        </nav>
      )}
    </main>
  );
}
