import React, { useEffect, useState } from "react";
import {
  EmptyState,
  ErrorState,
  LoadingState,
  PageHeader,
  StatusBadge,
} from "./components/UI";
import Checkout from "./Checkout";

const money = (value) =>
  Number(value).toLocaleString("en-IN", { style: "currency", currency: "INR" });

export default function Billing({ api, route, role }) {
  const company = role === "company";
  const [root, id] = route.split("/");
  const [page, change] = useState(0);
  const [data, set] = useState(null);
  const [error, fail] = useState("");
  const [busy, lock] = useState(false);
  const [version, reload] = useState(0);
  const [notice, notify] = useState("");
  const path = "invoices/" + id;
  function refresh(message = "") {
    notify(message);
    reload((v) => v + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    const options = { signal: controller.signal };
    set(null);
    fail("");
    async function load() {
      if (
        company &&
        (await api("me", options)).verificationStatus !== "VERIFIED"
      )
        return { restricted: true };
      if (!id) return api("invoices?size=10&page=" + page, options);
      const invoice = await api(path, options);
      const payments = invoice.issueDate
        ? await api(path + "/payments", options)
        : [];
      return { invoice, payments };
    }
    load()
      .then((result) => {
        if (!options.signal.aborted) set(result);
      })
      .catch((e) => {
        if (!options.signal.aborted) fail(e.message);
      });
    return () => controller.abort();
  }, [api, company, id, path, page, version]);

  async function run(action) {
    lock(true);
    fail("");
    notify("");
    try {
      await action();
    } catch (e) {
      fail(e.message);
    } finally {
      lock(false);
    }
  }
  function download(url, name) {
    run(async () => {
      const blob = await api(url);
      if (blob.type !== "application/pdf") throw new Error("PDF unavailable.");
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = name + ".pdf";
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 30000);
    });
  }
  function update(action, dueDate) {
    if (
      !window.confirm(
        action === "issue"
          ? "Issue this invoice? The due date will be final."
          : "Cancel this draft?",
      )
    )
      return;
    run(async () => {
      await api(path + "/" + action, {
        method: "PATCH",
        body: dueDate ? { dueDate } : undefined,
      });
      refresh(action === "issue" ? "Invoice issued." : "Draft cancelled.");
    });
  }
  const bill = data?.invoice;
  return (
    <main className="portal">
      {id && <a href={root}>← All invoices</a>}
      <div className="d-flex flex-wrap align-items-center justify-content-between">
        <PageHeader>
          {id ? bill?.invoiceNumber || "Invoice #" + id : "Invoices"}
        </PageHeader>
        <button
          className="btn btn-outline-success"
          disabled={busy}
          onClick={() => refresh()}
        >
          Refresh
        </button>
      </div>
      {notice && (
        <p role="status" className="alert alert-info">
          {notice}
        </p>
      )}
      {error && (
        <ErrorState retry={!data ? () => refresh() : undefined}>
          {error}
        </ErrorState>
      )}
      {!data && !error && <LoadingState>Loading billing details…</LoadingState>}
      {data?.restricted && (
        <p className="panel">
          Company verification is required.{" "}
          <a href="#company-profile">Review profile</a>
        </p>
      )}
      {data?.content?.length === 0 && <EmptyState>No invoices yet.</EmptyState>}
      {data?.content?.map((row) => (
        <a
          className="panel d-flex flex-wrap justify-content-between gap-3"
          key={row.invoiceId}
          href={root + "/" + row.invoiceId}
        >
          <div>
            {row.invoiceNumber || "Draft #" + row.invoiceId}
            <div className="text-secondary">
              {company ? row.customerName : row.companyName} · Installation #
              {row.requestId}
            </div>
          </div>
          <StatusBadge status={row.status} />
          <div>
            {money(row.total)}
            {row.issueDate && (
              <div className="text-secondary">
                Balance {money(row.outstandingBalance)}
              </div>
            )}
          </div>
        </a>
      ))}
      {data?.page?.totalPages > 1 && (
        <nav className="mt-3" aria-label="Invoice pages">
          <button
            className="btn"
            disabled={!page}
            onClick={() => change(page - 1)}
          >
            Previous
          </button>
          {page + 1} / {data.page.totalPages}
          <button
            className="btn"
            disabled={page + 1 >= data.page.totalPages}
            onClick={() => change(page + 1)}
          >
            Next
          </button>
        </nav>
      )}
      {bill && (
        <fieldset disabled={busy}>
          <section className="panel">
            <StatusBadge status={bill.status} />{" "}
            {bill.paymentStatus && <StatusBadge status={bill.paymentStatus} />}
            <h2 className="h5 fw-bold mt-3">
              {bill.companyName} · {bill.customerName}
            </h2>
            <p>{bill.serviceAddress}</p>
            <a
              href={
                (company ? "#company-requests/" : "#requests/") + bill.requestId
              }
            >
              Installation #{bill.requestId}
            </a>
            {bill.issueDate && (
              <p>
                Issued {bill.issueDate} · Due {bill.dueDate}
              </p>
            )}
            <table className="table my-3">
              <caption className="visually-hidden">Invoice charges and balance in Indian rupees</caption>
              <tbody>
                {[
                  ...Object.entries(bill.items),
                  ["Total", bill.total],
                  ...(bill.issueDate
                    ? [
                        ["Net paid", bill.amountPaid],
                        ["Refunded", bill.amountRefunded],
                        ["Balance due", bill.outstandingBalance],
                      ]
                    : []),
                ].map(([label, amount]) => (
                  <tr key={label}>
                    <th scope="row">{label}</th>
                    <td className="text-end">{money(amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {company && !bill.issueDate && !bill.cancelledAt && (
              <form
                className="d-flex flex-wrap align-items-end gap-2"
                onSubmit={(e) => {
                  e.preventDefault();
                  update("issue", e.currentTarget.due.value);
                }}
              >
                <label>
                  Due date
                  <input
                    required
                    name="due"
                    type="date"
                    className="form-control"
                  />
                </label>
                <button className="btn btn-success">Issue invoice</button>
                <button
                  type="button"
                  className="btn btn-outline-danger"
                  onClick={() => update("cancel")}
                >
                  Cancel draft
                </button>
              </form>
            )}
            {bill.issueDate && (
              <div className="d-flex gap-3 flex-wrap">
                <button
                  className="btn btn-outline-success"
                  onClick={() => download(path + "/pdf", bill.invoiceNumber)}
                >
                  Download invoice PDF
                </button>
                {!company &&
                  bill.status !== "CLOSED" &&
                  bill.outstandingBalance > 0 &&
                  !bill.cancelledAt && (
                    <Checkout
                      api={api}
                      path={path}
                      refresh={refresh}
                      run={run}
                      amount={money(bill.outstandingBalance)}
                    />
                  )}
              </div>
            )}
          </section>
          {bill.issueDate && (
            <section className="panel">
              <h2 className="h5 fw-bold">Payment history</h2>
              {!data.payments.length && <p>No payments recorded yet.</p>}
              {data.payments.map(({ payment, status, refunds }) => (
                <article className="border-top py-3" key={payment.paymentId}>
                  <strong>{money(payment.amountPaise / 100)}</strong>{" "}
                  <StatusBadge status={status} />
                  <p>
                    {payment.paymentId} · {payment.method} {payment.failureCode}
                  </p>
                  {refunds.map((r) => (
                    <p key={r.receipt}>
                      Refund · {money(r.amountPaise / 100)} · {r.state}
                    </p>
                  ))}
                  {!company && payment.capturedAt && (
                    <button
                      className="btn btn-outline-success"
                      onClick={() =>
                        download(
                          "payments/" + payment.paymentId + "/receipt",
                          payment.paymentId,
                        )
                      }
                    >
                      Download receipt PDF
                    </button>
                  )}
                </article>
              ))}
            </section>
          )}
        </fieldset>
      )}
    </main>
  );
}
