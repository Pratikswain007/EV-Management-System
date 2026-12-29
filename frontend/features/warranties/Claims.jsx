import React, { useState, useRef } from "react";
import {
  Read,
  Facts,
  Action,
  reason,
  invoiceLinks,
  words,
  money,
} from "./Shared";
import { schedule, passed } from "./Shared";
export const incidentFields = [
  [
    "category",
    "Issue type",
    [
      "CHARGER_HARDWARE_FAILURE",
      "CHARGING_PERFORMANCE_ISSUE",
      "ELECTRICAL_INSTALLATION_DEFECT",
      "SAFETY_CONCERN",
      "PHYSICAL_DAMAGE",
      "WARRANTY_REPLACEMENT_REQUEST",
      "WARRANTY_REPAIR_REQUEST",
      "OTHER_COVERED_ISSUE",
    ],
  ],
  [
    "component",
    "Component code (uppercase letters, numbers or underscores)",
    64,
    { pattern: "[A-Z0-9_]+" },
  ],
];
export function NewClaim(p) {
  const [incident, set] = useState(null),
    key = useRef(null);
  return (
    <section className="mt-4">
      <h2>Report a warranty issue</h2>
      <Action
        {...p}
        title="Check claim eligibility"
        method="GET"
        fields={[
          ...incidentFields,
          [
            "incidentDate",
            "Incident date (UTC)",
            "date",
            { max: new Date().toISOString().slice(0, 10) },
          ],
        ]}
        api={async (_, { body }) => {
          set(null);
          const result = await p.api(
            p.path + "/claim-eligibility?" + new URLSearchParams(body),
          );
          return { body, result };
        }}
        done={set}
      />
      {incident && (
        <div className="panel" role="status">
          <Facts data={incident.body} />
          <strong>{words(incident.result.result)}</strong>
          {incident.result.eligible && (
            <Action
              {...p}
              title="Submit claim"
              path={p.path + "/claims"}
              base={incident.body}
              fields={[
                ["description", "Describe the incident", 2000],
                [
                  "usageDetails",
                  "Usage details (optional)",
                  1000,
                  { required: false },
                ],
                [
                  "errorCode",
                  "Error code (optional)",
                  100,
                  { required: false },
                ],
              ]}
              transform={(v) => {
                const payload = JSON.stringify(v);
                if (key.current?.payload !== payload)
                  key.current = { payload, id: crypto.randomUUID() };
                return { ...v, requestKey: key.current.id };
              }}
              done={(c) => (location.hash = p.root + "/claims/" + c.id)}
            />
          )}
        </div>
      )}
    </section>
  );
}
const cost = (name) => [
  name,
  words(name),
  "number",
  { min: 0, max: 999999999999 },
];
const costs = [cost("partsPaise"), cost("labourPaise")];
const replacement = ["replacement", "Replacement required", "checkbox"];
const notes = ["notes", "Work details, parts and technician notes", 2000];
const quote = [...costs, cost("payablePaise"), replacement];
function actions(x, role) {
  const a = [],
    is = (...states) => states.includes(x.status);
  if (
    role !== "admin" &&
    is(
      "SUBMITTED",
      "TRIAGED",
      "INFORMATION_REQUIRED",
      "INSPECTION_REQUIRED",
      "INSPECTION_PAYMENT_PENDING",
      "INSPECTION_PAID",
      "INSPECTION_SCHEDULED",
      "PARTIALLY_APPROVED",
      "SERVICE_PAYMENT_PENDING",
    )
  )
    a.push(["cancel", "Cancel claim"]);
  if (role === "customer") {
    if (is("INFORMATION_REQUIRED")) a.push(["respond", "Send response"]);
    if (is("PARTIALLY_APPROVED"))
      a.push([
        "accept-quotation",
        "Accept quotation · " + money(x.payable / 100),
      ]);
    if (
      is("PARTIALLY_APPROVED", "SERVICE_PAYMENT_PENDING", "PAYMENT_REVIEW") ||
      (is("RESOLVED", "REJECTED") &&
        Date.parse(x.dispute_until + "Z") > Date.now())
    )
      a.push(["dispute"]);
  }
  if (role === "company") {
    if (is("SUBMITTED")) a.push(["triage"]);
    if (is("TRIAGED"))
      a.push(
        ["request-information"],
        [
          "inspection",
          "Require inspection · ₹300",
          [["waiveFee", "Waive inspection fee", "checkbox"]],
        ],
      );
    if (is("INSPECTION_REQUIRED", "INSPECTION_PAID"))
      a.push(["inspection/schedule", "Schedule inspection", [schedule]]);
    if (is("INSPECTION_SCHEDULED"))
      a.push(["inspection/result", "Record inspection", [passed]]);
    if (is("TRIAGED", "INSPECTION_PASSED"))
      a.push(
        ["approve", "Approve full coverage", [replacement]],
        ["quotation", "Offer paid service", quote],
      );
    if (is("TRIAGED", "INSPECTION_PASSED", "INSPECTION_FAILED"))
      a.push(["reject"]);
    if (is("APPROVED", "SERVICE_PAID") && !x.replacement)
      a.push(["schedule-service", null, [schedule]]);
    if (is("SERVICE_SCHEDULED")) a.push(["service-start"]);
    if (is("IN_SERVICE"))
      a.push(["service-complete", "Complete repair", [...costs, notes]]);
    if (
      is("APPROVED", "SERVICE_PAID", "IN_SERVICE") &&
      (!x.accepted || x.replacement)
    )
      a.push(["replacement", "Approve replacement"]);
    if (is("REPLACEMENT_APPROVED"))
      a.push(["replacement", "Start replacement", [notes]]);
    if (is("REPAIR_COMPLETED", "REPLACEMENT_COMPLETED")) a.push(["resolve"]);
  }
  if (role === "admin") {
    if (is("CLOSED")) a.push(["reopen"]);
    else if (is("ADMIN_REVIEW")) {
      a.push(
        ["resume", "Resume previous workflow"],
        ["close", "Close reviewed decision"],
      );
      if (!x.accepted && !x.successor_asset)
        for (const outcome of ["FULLY_COVERED", "EXCLUDED", "QUOTE"])
          a.push([
            "override",
            "Override · " + words(outcome),
            outcome === "QUOTE"
              ? quote
              : outcome === "EXCLUDED"
                ? []
                : [replacement],
            { outcome },
          ]);
    } else if (!is("CANCELLED")) a.push(["review", "Start admin review"]);
    if (is("REPLACEMENT_IN_PROGRESS"))
      a.push([
        "finalize-replacement",
        "Finalize replacement",
        [
          ...costs,
          ["assetVersion", "Current charger version", "number", { min: 0 }],
          ["manufacturer", "Manufacturer", 100],
          ["model", "Model", 100],
          ["serialNumber", "New serial number", 128],
        ],
      ]);
  }
  if (
    role !== "customer" &&
    is("RESOLVED", "REJECTED") &&
    Date.parse(x.dispute_until + "Z") <= Date.now()
  )
    a.push(["close"]);
  return a;
}
function Evidence({ p, x, path }) {
  const file = useRef();
  return (
    <Action
      {...p}
      title="Record evidence metadata"
      path={path + "/documents"}
      fields={[
        [
          "kind",
          "Evidence type",
          [
            "PHOTO",
            "VIDEO",
            "DIAGNOSTIC_REPORT",
            "INSPECTION_REPORT",
            "SERVICE_REPORT",
            "REPLACEMENT_CERTIFICATE",
            "INVOICE",
          ],
        ],
      ]}
      transform={async (v) => {
        const f = file.current.files[0],
          ext = f.name.split(".").pop();
        if (
          !/^[a-zA-Z0-9_-]{1,130}\.(jpg|jpeg|png|pdf|mp4)$/.test(f.name) ||
          f.type !==
            {
              jpg: "image/jpeg",
              jpeg: "image/jpeg",
              png: "image/png",
              pdf: "application/pdf",
              mp4: "video/mp4",
            }[ext] ||
          !f.size ||
          f.size > (ext === "mp4" ? 50 : 10) * 1048576
        )
          throw Error("Check filename, file type and size.");
        const bytes = new Uint8Array(
          await crypto.subtle.digest("SHA-256", await f.arrayBuffer()),
        );
        return {
          ...v,
          version: x.version,
          fileName: f.name,
          mime: f.type,
          bytes: f.size,
          sha256: Array.from(bytes, (n) =>
            n.toString(16).padStart(2, "0"),
          ).join(""),
        };
      }}
    >
      <label>
        Local file · only metadata and checksum are sent
        <input
          ref={file}
          type="file"
          accept=".jpg,.jpeg,.png,.pdf,.mp4"
          className="form-control"
          required
        />
      </label>
      <small>
        JPEG, PNG or PDF up to 10 MiB. MP4 up to 50 MiB. Use letters, digits,
        underscores and hyphens before the lowercase extension. Keep your
        original file.
      </small>
    </Action>
  );
}
export function Claim(p) {
  const path = "warranty-claims/" + p.id;
  return (
    <Read {...p} path={path}>
      {(x) => (
        <>
          <section className="panel">
            <h2>
              Claim #{x.id} · {words(x.status)}
            </h2>
            <a href={p.root + "/" + x.warranty_id}>
              Warranty W-{x.warranty_id}
            </a>{" "}
            ·{" "}
            <a
              href={p.root.replace("warranties", "chargers") + "/" + x.asset_id}
            >
              Charger #{x.asset_id}
            </a>
            <Facts data={x} />
          </section>
          {invoiceLinks(x.invoices, p.role)}
          {actions(x, p.role).map(([action, title, fields = [], base]) => (
            <Action
              {...p}
              key={title || action}
              title={title || words(action)}
              path={path + "/" + action}
              fields={[...fields, reason]}
              base={{ version: x.version, ...base }}
              confirm={
                [
                  "cancel",
                  "override",
                  "finalize-replacement",
                  "accept-quotation",
                  "reject",
                  "close",
                ].includes(action)
                  ? "I confirm this decision"
                  : null
              }
              transform={(v) => {
                if (v.passed) v.passed = v.passed === "Passed";
                if (
                  v.payablePaise != null &&
                  (!v.payablePaise ||
                    v.payablePaise > v.partsPaise + v.labourPaise)
                )
                  throw Error(
                    "Customer share must be positive and within the total cost.",
                  );
                if (action === "finalize-replacement") {
                  const {
                    assetVersion,
                    manufacturer,
                    model,
                    serialNumber,
                    ...rest
                  } = v;
                  return {
                    ...rest,
                    asset: {
                      version: assetVersion,
                      manufacturer,
                      model,
                      serialNumber,
                      reason: v.reason,
                    },
                  };
                }
                return v;
              }}
            />
          ))}
          {!["CLOSED", "CANCELLED"].includes(x.status) && (
            <Evidence {...{ p, x, path }} />
          )}
          {[
            "history",
            "documents",
            ...(p.role === "admin" ? ["asset-history", "payment-history"] : []),
          ].map((view) => (
            <details className="panel my-2" key={view}>
              <summary>{words(view)}</summary>
              <Read {...p} path={path + "/" + view}>
                {(data) => <Facts data={data} />}
              </Read>
            </details>
          ))}
        </>
      )}
    </Read>
  );
}
