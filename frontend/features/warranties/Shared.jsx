import React, { useState, useRef } from "react";
import { LoadingState, EmptyState, ErrorState } from "../../components/UI";
import { useResource } from "../support/supportApi";

export const words = (s) =>
  String(s)
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replaceAll("_", " ")
    .replaceAll("-", " ")
    .toLowerCase()
    .replace(/^./, (x) => x.toUpperCase());
export const money = (n) =>
  Number(n).toLocaleString("en-IN", { style: "currency", currency: "INR" });
export function Read({
  api,
  path,
  revision,
  children,
  empty = "No records yet.",
}) {
  const { data, error, refresh } = useResource(api, path, revision);
  return error ? (
    <ErrorState retry={refresh}>{error.message}</ErrorState>
  ) : !data ? (
    <LoadingState />
  ) : Array.isArray(data) && !data.length ? (
    <EmptyState>{empty}</EmptyState>
  ) : (
    children(data)
  );
}
export function Facts({ data }) {
  if (Array.isArray(data))
    return data.length ? (
      data.map((row, i) => (
        <div className="border-top pt-2" key={i}>
          <Facts data={row} />
        </div>
      ))
    ) : (
      <p>No entries yet.</p>
    );
  return (
    <dl className="row mb-1">
      {Object.entries(data)
        .filter(
          ([k, v]) => v != null && !["invoices", "request_key"].includes(k),
        )
        .map(([k, v]) => (
          <React.Fragment key={k}>
            <dt className="col-sm-4">{words(k)}</dt>
            <dd
              className="col-sm-8 text-break"
              style={{ whiteSpace: "pre-wrap" }}
            >
              {typeof v === "object" ? (
                <Facts data={v} />
              ) : typeof v === "boolean" ? (
                v ? (
                  "Yes"
                ) : (
                  "No"
                )
              ) : /paise$|^payable$/i.test(k) ? (
                money(v / 100)
              ) : (
                String(v)
              )}
            </dd>
          </React.Fragment>
        ))}
    </dl>
  );
}
export function Pages({ api, path, children, size = 20, ...props }) {
  const [page, set] = useState(0);
  return (
    <>
      <Read
        {...props}
        api={api}
        path={
          path +
          (path.includes("?") ? "&" : "?") +
          "page=" +
          page +
          "&size=" +
          size
        }
      >
        {(rows) => (
          <>
            {children(rows)}
            {rows.length === size && (
              <button
                className="btn btn-outline-secondary"
                onClick={() => set(page + 1)}
              >
                Next page
              </button>
            )}
          </>
        )}
      </Read>
      <div className="my-2">
        Page {page + 1}{" "}
        {page > 0 && (
          <button
            className="btn btn-outline-secondary"
            onClick={() => set(page - 1)}
          >
            Previous page
          </button>
        )}
      </div>
    </>
  );
}
export const reason = ["reason", "Reason or message", 500];
export const idField = (k) => [k, words(k), "number", { min: 1 }];
export function Action({
  api,
  path,
  title,
  fields = [],
  base = {},
  method = "POST",
  done,
  transform = (x) => x,
  confirm,
  children,
  initial = {},
  open = false,
}) {
  const [busy, set] = useState(false),
    [error, fail] = useState("");
  const lock = useRef(false);
  async function submit(e) {
    e.preventDefault();
    if (lock.current) return;
    const form = e.currentTarget;
    lock.current = true;
    set(true);
    fail("");
    try {
      const values = { ...base };
      for (const [name, label, type] of fields) {
        const input = form.elements.namedItem(name);
        const v = input.value.trim();
        if (input.required && !v) throw Error("Complete " + label + ".");
        if (type === "checkbox") values[name] = input.checked;
        else if (v) values[name] = type === "number" ? Number(v) : v;
      }
      const body = await transform(values);
      const result = await api(path, { method, body });
      done(result, title + " · Saved successfully.");
    } catch (ex) {
      fail(
        ex.message +
          (ex.status === 409
            ? " Refresh and check the current version and eligibility."
            : ""),
      );
    } finally {
      lock.current = false;
      set(false);
    }
  }
  return (
    <details className="panel my-2" open={open || undefined}>
      <summary className="fw-bold">{title}</summary>
      <form onSubmit={submit}>
        <fieldset className="d-grid gap-3 pt-3" disabled={busy}>
          {children}
          {fields.map(([name, label, type, props]) => {
            const attr = {
              name,
              required: type !== "checkbox",
              defaultValue: initial[name],
              ...props,
            };
            return (
              <label key={name}>
                {type === "checkbox" ? (
                  <>
                    <input
                      type="checkbox"
                      name={name}
                      defaultChecked={initial[name]}
                    />{" "}
                    {label}
                  </>
                ) : (
                  <>
                    {label}
                    {Array.isArray(type) ? (
                      <select className="form-select" {...attr}>
                        <option value="">Choose…</option>
                        {type.map((x) => (
                          <option value={x} key={x}>
                            {words(x)}
                          </option>
                        ))}
                      </select>
                    ) : typeof type === "number" && type > 150 ? (
                      <textarea
                        className="form-control"
                        maxLength={type}
                        {...attr}
                      />
                    ) : (
                      <input
                        className="form-control"
                        type={typeof type === "number" ? "text" : type}
                        maxLength={typeof type === "number" ? type : undefined}
                        {...attr}
                      />
                    )}
                  </>
                )}
              </label>
            );
          })}
          {confirm && (
            <label>
              <input type="checkbox" required /> {confirm}
            </label>
          )}
          {error && <ErrorState>{error}</ErrorState>}
          <div>
            <button className="btn btn-success">
              {busy ? "Saving…" : title}
            </button>
          </div>
        </fieldset>
      </form>
    </details>
  );
}
export function invoiceLinks(rows, role) {
  return rows?.map((x) => (
    <article className="panel my-2" key={x.invoice_id}>
      <h3 className="h6">
        {words(x.purpose)} · Invoice #{x.invoice_id}
      </h3>
      {money(
        x.claim_id != null || x.captured != null ? x.amount / 100 : x.amount,
      )}{" "}
      · Captured {money((x.captured ?? x.captured_paise ?? 0) / 100)} · Refunded{" "}
      {money((x.refunded ?? x.refunded_paise ?? 0) / 100)}
      {role !== "admin" && (
        <div>
          <a
            href={
              (role === "company" ? "#company-invoices/" : "#invoices/") +
              x.invoice_id
            }
          >
            Open invoice{" "}
            {role === "customer" && !x.collection_closed ? "and checkout" : ""}
          </a>
        </div>
      )}
    </article>
  ));
}
export const schedule = ["scheduledAt", "Appointment (UTC)", "datetime-local"];
export const passed = ["passed", "Inspection outcome", ["Passed", "Failed"]];
