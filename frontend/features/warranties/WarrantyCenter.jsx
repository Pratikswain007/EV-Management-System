import React, { useState } from "react";
import { PageHeader } from "../../components/UI";
import { Pages, Facts, words, money } from "./Shared";
import { Coverage, Purchase, Plans, Register, Policy } from "./Coverage";
import { Claim } from "./Claims";

function Queue(p) {
  const [filters, set] = useState("");
  const claims = ["claims", "overdue", "disputes", "risk-review"].includes(
    p.tab,
  );
  const review = p.tab === "payment-review";
  const path = claims
    ? "warranty-claims" + (p.tab === "claims" ? "" : "/" + p.tab)
    : review
      ? "warranties/requests/payment-review"
      : p.tab === "coverage"
        ? "warranties"
        : "warranties/" + p.tab;
  return (
    <>
      {claims && (
        <form
          className="panel row g-2 mb-3"
          onSubmit={(e) => {
            e.preventDefault();
            set(
              new URLSearchParams(
                [...new FormData(e.currentTarget)].filter(([, v]) => v),
              ).toString(),
            );
          }}
        >
          {[
            "status",
            "assetId",
            "warrantyId",
            "from",
            "to",
            ...(p.role === "admin" ? ["customerId", "companyId"] : []),
          ].map((k) => (
            <label className="col-sm-6 col-lg-3" key={k}>
              {words(k)}
              <input
                className="form-control"
                name={k}
                type={
                  k.endsWith("Id") ? "number" : k === "status" ? "text" : "date"
                }
                min={k.endsWith("Id") ? 1 : undefined}
                placeholder={k === "status" ? "SUBMITTED" : ""}
              />
            </label>
          ))}
          <div>
            <button className="btn btn-success">Filter claims</button>{" "}
            <button
              type="reset"
              className="btn btn-outline-secondary"
              onClick={() => set("")}
            >
              Clear
            </button>
          </div>
        </form>
      )}
      <Pages
        {...p}
        key={filters}
        path={path + (filters ? "?" + filters : "")}
        size={claims || review || p.tab === "revenue" ? 50 : 20}
      >
        {(rows) =>
          rows.map((x) => {
            if (p.tab === "revenue")
              return (
                <article key={x.invoice_id} className="panel my-2">
                  <Facts data={x} />
                </article>
              );
            const url =
              p.root +
              "/" +
              (claims
                ? "claims/" + x.id
                : x.warrantyId
                  ? x.warrantyId
                  : "requests/" + x.id);
            return (
              <article key={url} className="panel my-2">
                <h2 className="h5">
                  <a href={url}>
                    {claims
                      ? words(x.category) + " · #" + x.id
                      : x.warrantyId
                        ? x.planName + " · W-" + x.warrantyId
                        : words(x.kind) + " · #" + x.id}
                  </a>
                </h2>
                <strong>{words(x.status || x.coverageStatus)}</strong> · Charger
                #{x.assetId ?? x.asset_id}
                <div>
                  {claims
                    ? "Incident " + x.incident_date + " · " + x.component
                    : x.warrantyId
                      ? x.serialNumber +
                        " · " +
                        x.startsOn +
                        " – " +
                        x.expiresOn
                      : money(x.pricePaise / 100) +
                        " · " +
                        x.months +
                        " months"}
                </div>
              </article>
            );
          })
        }
      </Pages>
    </>
  );
}
export default function WarrantyCenter({ api, role, route }) {
  const [root, part = "", child, extra] = route.split("/");
  const numeric = (s) => /^[1-9]\d*$/.test(s);
  const tab = !part || numeric(part) ? "coverage" : part,
    id = numeric(part) ? part : child;
  const [revision, set] = useState(0),
    [notice, notify] = useState("");
  function refresh() {
    set((n) => n + 1);
  }
  const tabs = {
    coverage: "Coverage",
    requests: "Extensions & renewals",
    claims: "Claims",
    ...(role !== "customer"
      ? {
          plans: "Plans",
          register: "Register",
          policy: "Policy",
          revenue: "Revenue",
        }
      : {}),
    ...(role === "admin"
      ? {
          "payment-review": "Payment review",
          overdue: "Overdue",
          disputes: "Disputes",
          "risk-review": "Risk review",
        }
      : {}),
  };
  const props = {
    api,
    role,
    root,
    tab,
    id,
    revision,
    done: (_, message) => {
      notify(message);
      refresh();
    },
  };
  const View =
    tab === "register"
      ? Register
      : tab === "plans"
        ? Plans
        : tab === "policy"
          ? Policy
          : !id
            ? Queue
            : tab === "coverage"
              ? Coverage
              : tab === "claims"
                ? Claim
                : Purchase;
  return (
    <main className="portal text-break">
      <PageHeader>Warranties</PageHeader>
      <nav
        aria-label="Warranty sections"
        className="d-flex gap-2 flex-wrap mb-3"
      >
        {Object.entries(tabs).map(([key, label]) => (
          <a
            key={key}
            className={
              "btn btn-sm " +
              (tab === key ? "btn-success" : "btn-outline-secondary")
            }
            aria-current={tab === key ? "page" : undefined}
            href={key === "coverage" ? root : root + "/" + key}
          >
            {label}
          </a>
        ))}
      </nav>
      <div className="d-flex align-items-center justify-content-between mb-3">
        <span>Dates and appointments in UTC</span>
        <button
          className="btn btn-outline-secondary"
          onClick={() => {
            notify("");
            refresh();
          }}
        >
          Refresh
        </button>
      </div>
      {notice && (
        <p className="alert alert-success" role="status">
          {notice}
        </p>
      )}
      {Object.hasOwn(tabs, tab) &&
      extra === undefined &&
      (!id ||
        (numeric(id) &&
          ["coverage", "claims", "requests", "register"].includes(tab))) ? (
        <View key={revision} {...props} />
      ) : (
        <p role="alert">Unknown warranty page. Select a section above.</p>
      )}
    </main>
  );
}
