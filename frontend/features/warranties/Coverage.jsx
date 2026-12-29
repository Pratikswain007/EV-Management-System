import { schedule, passed } from "./Shared";
import React, { useState, useRef } from "react";
import {
  Read,
  Pages,
  Action,
  Facts,
  words,
  money,
  reason,
  idField,
  invoiceLinks,
} from "./Shared";
import { NewClaim, incidentFields } from "./Claims";
const date = ["startsOn", "Coverage starts (UTC)", "date"];
const flag = (k) => [k, words(k), "checkbox"];
const positive = (k, max) => [k, words(k), "number", { min: 1, max }];
export function Register(props) {
  return (
    <Action
      {...props}
      open
      title="Register existing coverage"
      path="warranties"
      fields={[idField("assetId"), idField("planId"), date]}
      initial={{ assetId: props.id }}
      done={(w) => (location.hash = props.root + "/" + w.warrantyId)}
    >
      <p>
        Use an active charger and an enabled plan from its installer.
        Registration does not collect payment.
      </p>
    </Action>
  );
}
export function Plans(p) {
  const company = p.role === "company";
  return (
    <>
      {company && (
        <Action
          {...p}
          title="Create plan"
          path="warranties/plans"
          fields={[
            ["provider", "Provider", 120],
            ["planName", "Plan name", 120],
            positive("months", 600),
            [
              "priceInr",
              "Price in INR",
              "number",
              { min: 0, max: 9999999999.99, step: 0.01 },
            ],
            ["coverage", "Coverage", 2000],
            ["exclusions", "Exclusions", 2000],
          ]}
        />
      )}
      <Pages {...p} path="warranties/plans">
        {(rows) =>
          rows.map((x) => {
            const path = "warranties/plans/" + x.planId;
            return (
              <article className="panel my-3" key={path}>
                <h2>
                  {x.planName} · #{x.planId}
                </h2>
                <Facts data={x} />
                {company && x.enabled && (
                  <>
                    <Action
                      {...p}
                      path={path + "/options"}
                      title="Set purchase options"
                      initial={x}
                      method="PUT"
                      fields={[
                        [
                          "family",
                          "Coverage family",
                          40,
                          { pattern: "[A-Z0-9_]+" },
                        ],
                        flag("sellExtension"),
                        flag("sellRenewal"),
                      ]}
                    >
                      <p>
                        Set the family before first use. Paid options require a
                        positive price.
                      </p>
                    </Action>
                    <Action
                      {...p}
                      path={path + "/claim-rules"}
                      title="Add coverage rule"
                      fields={[
                        ...incidentFields,
                        ["covered", "Coverage", ["Covered", "Excluded"]],
                      ]}
                      transform={(v) => ({
                        ...v,
                        covered: v.covered === "Covered",
                      })}
                    >
                      <p>
                        Rules are permanent. Add them before first issuance or
                        purchase.
                      </p>
                    </Action>
                    <Action
                      {...p}
                      path={path + "/retire"}
                      title="Retire plan"
                      confirm="Stop new registrations under this plan"
                    />
                  </>
                )}
              </article>
            );
          })
        }
      </Pages>
    </>
  );
}
export function Policy(p) {
  return p.role === "admin" ? (
    <Read {...p} path="warranties/policies">
      {(data) => <Facts data={data} />}
    </Read>
  ) : (
    <Read {...p} path="warranties/policy">
      {(data) => (
        <Action
          {...p}
          open
          initial={data}
          path="warranties/policy"
          title="Save renewal policy"
          method="PUT"
          fields={[
            positive("extensionDays", 3650),
            positive("renewalDays", 3650),
            positive("maxYears", 100),
            positive("approvalDays", 365),
            positive("inspectionDays", 365),
            flag("inspectExtension"),
            flag("inspectRenewal"),
          ]}
        />
      )}
    </Read>
  );
}
function Certificate({ api, path, id }) {
  const [notice, set] = useState("");
  async function download() {
    set("Downloading…");
    try {
      const pdf = await api(path + "/certificate");
      if (pdf.type !== "application/pdf")
        throw Error("Invalid certificate response.");
      const url = URL.createObjectURL(pdf),
        a = document.createElement("a");
      a.href = url;
      a.download = "warranty-" + id + ".pdf";
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 30000);
      set("Download started.");
    } catch (e) {
      set(e.message);
    }
  }
  return (
    <>
      <button
        className="btn btn-outline-secondary"
        disabled={notice === "Downloading…"}
        onClick={download}
      >
        Download certificate (PDF)
      </button>{" "}
      <span role="status">{notice}</span>
    </>
  );
}
function Offer({ p, x, w }) {
  const key = useRef(null);
  return (
    <Action
      {...p}
      title={x.planName + " · " + x.months + " months · " + money(x.priceInr)}
      path={"warranties/" + p.id + "/" + w.kind.toLowerCase() + "s"}
      transform={() => ({
        planId: x.planId,
        requestKey: (key.current ??= crypto.randomUUID()),
      })}
      confirm={"Request this " + w.kind.toLowerCase()}
      done={(d) => (location.hash = p.root + "/requests/" + d.request.id)}
    >
      <Facts data={x} />
    </Action>
  );
}
export function Coverage(p) {
  const path = "warranties/" + p.id;
  return (
    <Read {...p} path={path}>
      {(x) => (
        <>
          <section className="panel my-3">
            <h2>
              {x.planName} · {words(x.coverageStatus)}
            </h2>
            <a
              href={p.root.replace("warranties", "chargers") + "/" + x.assetId}
            >
              Charger #{x.assetId} · {x.serialNumber}
            </a>
            <Facts data={x} />
            <Certificate {...p} path={path} />
          </section>
          {p.role === "customer" && (
            <>
              <h2>Extend or renew</h2>
              <Read {...p} path={path + "/eligibility"}>
                {(w) => (
                  <section className="panel">
                    <p>
                      {words(w.kind)} · {words(w.eligibility)} · Deadline{" "}
                      {w.cutoff}
                    </p>
                    <p>
                      {w.inspection
                        ? "Inspection required (₹300)."
                        : "The installer may request an inspection."}{" "}
                      Renewal gaps remain uncovered.
                    </p>
                    {w.eligibility === "ELIGIBLE" && (
                      <Read
                        {...p}
                        path={path + "/available-plans"}
                        empty="No eligible plans available."
                      >
                        {(plans) =>
                          plans.map((plan) => (
                            <Offer key={plan.planId} p={p} x={plan} w={w} />
                          ))
                        }
                      </Read>
                    )}
                  </section>
                )}
              </Read>
              <NewClaim {...p} path={path} />
            </>
          )}
          {p.role === "admin" && (
            <>
              {x.coverageStatus !== "CANCELLED" &&
                [
                  "CORRECT",
                  x.coverageStatus === "SUSPENDED" ? "RESUME" : "SUSPEND",
                  "CANCEL",
                ].map((action) => (
                  <Action
                    {...p}
                    key={action}
                    path={path}
                    method="PATCH"
                    title={words(action) + " warranty"}
                    fields={action === "CORRECT" ? [date, reason] : [reason]}
                    base={{ version: x.version, action }}
                    confirm={
                      action === "CANCEL" ? "Permanently cancel coverage" : null
                    }
                  />
                ))}
              <h2>Audit history</h2>
              <Read {...p} path={path + "/history"}>
                {(data) => <Facts data={data} />}
              </Read>
            </>
          )}
          <h2>Coverage history</h2>
          <Read {...p} path={path + "/coverage-history"}>
            {(rows) =>
              rows.map((y) => (
                <p key={y.warrantyId}>
                  <a href={p.root + "/" + y.warrantyId}>
                    W-{y.warrantyId} · {y.startsOn} – {y.expiresOn} ·{" "}
                    {words(y.coverageStatus)}
                  </a>
                </p>
              ))
            }
          </Read>
        </>
      )}
    </Read>
  );
}
export function Purchase(p) {
  const path = "warranties/requests/" + p.id;
  return (
    <Read {...p} path={path}>
      {({ request: x, invoices, inspectionFeePaise }) => {
        const a = [],
          s = x.status;
        if (
          [
            "SUBMITTED",
            "UNDER_REVIEW",
            "INSPECTION_REQUIRED",
            "INSPECTION_PASSED",
            "PAYMENT_PENDING",
          ].includes(s) &&
          p.role !== "admin"
        )
          a.push([p.role === "customer" ? "cancel" : "reject"]);
        if (p.role === "company") {
          if (s === "SUBMITTED") a.push(["review"]);
          if (s === "UNDER_REVIEW")
            a.push(["inspection", "Require inspection · ₹300"]);
          if (s === "INSPECTION_PAID")
            a.push(["inspection", "Schedule inspection", schedule]);
          if (s === "INSPECTION_SCHEDULED")
            a.push(["inspection/result", "Record inspection", passed]);
          if (
            s === "INSPECTION_PASSED" ||
            (s === "UNDER_REVIEW" && !x.inspectionRequired)
          )
            a.push(["approve"]);
        }
        if (p.role === "admin" && s === "PAYMENT_REVIEW" && !x.successorId)
          a.push(["retry-issuance"]);
        return (
          <>
            <section className="panel">
              <h2>
                {words(x.kind)} · {words(s)}
              </h2>
              <a href={p.root + "/" + x.originalId}>Original warranty</a>{" "}
              {x.successorId && (
                <a href={p.root + "/" + x.successorId}>Issued warranty</a>
              )}
              <Facts data={{ ...x, inspectionFeePaise }} />
            </section>
            {invoiceLinks(invoices, p.role)}
            {a.map(([action, label, field]) => (
              <Action
                {...p}
                key={action}
                title={label || words(action) + " request"}
                path={path + "/" + action}
                base={{ version: x.version }}
                fields={field ? [field, reason] : [reason]}
                transform={(v) =>
                  v.passed ? { ...v, passed: v.passed === "Passed" } : v
                }
              />
            ))}
            <h2>Request history</h2>
            <Read {...p} path={path + "/history"}>
              {(data) => <Facts data={data} />}
            </Read>
          </>
        );
      }}
    </Read>
  );
}
