import { inboxRoute } from "./Notifications";
import React, { useEffect, useState } from "react";
import {
  Activity,
  AlertTriangle,
  CalendarDays,
  CheckCircle2,
  ClipboardList,
  CreditCard,
  FileCheck2,
  Users,
} from "lucide-react";
import {
  EmptyState,
  ErrorState,
  LoadingState,
  PageHeader,
  StatusBadge,
  SummaryCard,
} from "./components/UI";

const config = {
  customer: {
    title: "Customer dashboard",
    subtitle: "A quick view of your installation journey.",
    cards: [
      ["activeRequests", "Active requests", ClipboardList],
      ["pendingRequests", "Pending requests", Activity],
      ["upcomingVisits", "Upcoming visits", CalendarDays],
      ["reportsAwaitingConfirmation", "Reports to review", FileCheck2],
    ],
  },
  company: {
    title: "Company dashboard",
    subtitle: "Keep your installation pipeline moving.",
    cards: [
      ["activeRequests", "Active requests", ClipboardList],
      ["quotationsAwaitingDecision", "Quotes awaiting action", FileCheck2],
      ["upcomingVisits", "Upcoming visits", CalendarDays],
      ["unassignedVisits", "Unassigned visits", Users],
    ],
  },
  admin: {
    title: "Admin dashboard",
    subtitle: "Monitor accounts, operations, and payment exceptions.",
    cards: [
      ["pendingVerifications", "Pending verifications", FileCheck2],
      ["openPaymentCases", "Open payment cases", CreditCard],
      ["escalatedCases", "Escalated cases", AlertTriangle],
      ["orderExceptions", "Order exceptions", Activity],
    ],
  },
};

function number(value) {
  return typeof value === "number" ? value.toLocaleString() : "—";
}

function CustomerCompanyDetails({ data, role }) {
  const visits = data.nextVisits || [];
  return (
    <>
      <section className="panel">
        <div className="d-flex justify-content-between align-items-center gap-3">
          <div>
            <h2 className="h5 fw-bold mb-1">Upcoming visits</h2>
            <p className="mb-0">
              Your next scheduled installation appointments.
            </p>
          </div>
          <CalendarDays className="text-secondary" aria-hidden="true" />
        </div>
        {!visits.length ? (
          <EmptyState>No upcoming visits are scheduled yet.</EmptyState>
        ) : (
          <div className="dashboard-list">
            {visits.map((visit) => (
              <a
                className="dashboard-list-item"
                key={visit.requestId}
                href={
                  (role === "company" ? "#company-requests/" : "#requests/") +
                  visit.requestId
                }
              >
                <span>
                  Installation #{visit.requestId}
                  <small className="d-block text-secondary">
                    {new Date(visit.startsAt).toLocaleString()}
                  </small>
                </span>
                <StatusBadge
                  status={visit.technicianAssigned ? "ASSIGNED" : "PENDING"}
                />
              </a>
            ))}
          </div>
        )}
      </section>
      <section className="panel dashboard-callout">
        <CreditCard aria-hidden="true" />
        <div>
          <h2 className="h5 fw-bold">Outstanding billing</h2>
          <p>
            {data.billing.outstandingInvoices} outstanding · INR{" "}
            {number(data.billing.outstandingInr)}
          </p>
          <a href={role === "company" ? "#company-invoices" : "#invoices"}>
            View invoices →
          </a>
        </div>
      </section>
    </>
  );
}

const adminLinks = {
  pendingVerifications: "#admin-companies/pending",
  openPaymentCases: "#admin-payments/cases/open",
  escalatedCases: "#admin-payments/cases/escalated",
  orderExceptions: "#admin-payments/orders",
};

function AdminDetails({ data }) {
  return (
    <section className="panel">
      <h2 className="h5 fw-bold">Operations overview</h2>
      <p>
        <a href="#admin-payments/refunds">
          Refund exceptions ({number(data.refundExceptions)})
        </a>{" "}
        ·{" "}
        <a href="#admin-payments/orders">
          Order exceptions ({number(data.orderExceptions)})
        </a>
      </p>
      <div className="d-flex flex-wrap gap-2">
        <a className="btn btn-outline-success" href="#admin-companies">
          Review companies
        </a>
        <a className="btn btn-outline-success" href="#admin-customers">
          Review customers
        </a>
        <a className="btn btn-outline-success" href="#admin-tracking">
          Track installation
        </a>
      </div>
    </section>
  );
}

export default function Dashboard({ role, api }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [verification, setVerification] = useState(null);
  const [version, reload] = useState(0);
  const details = config[role];
  useEffect(() => {
    const controller = new AbortController();
    setData(null);
    setError("");
    setVerification(null);
    async function load() {
      if (role === "company") {
        const profile = await api("me", { signal: controller.signal });
        if (controller.signal.aborted) return;
        if (profile.verificationStatus !== "VERIFIED") {
          setVerification(profile.verificationStatus || "UNKNOWN");
          return;
        }
      }
      return api("dashboard", { signal: controller.signal });
    }
    load()
      .then((result) => {
        if (!controller.signal.aborted && result) setData(result);
      })
      .catch((e) => {
        if (!controller.signal.aborted) setError(e.message);
      });
    return () => controller.abort();
  }, [api, role, version]);
  return (
    <main className="portal">
      <div className="dashboard-heading">
        <div>
          <small>{role.toUpperCase()} PORTAL</small>
          <PageHeader>{details.title}</PageHeader>
          <p>{details.subtitle}</p>
        </div>
        <button
          className="btn btn-outline-success"
          onClick={() => reload((value) => value + 1)}
        >
          Refresh
        </button>
      </div>
      {error && (
        <ErrorState retry={() => reload((value) => value + 1)}>
          {error}
        </ErrorState>
      )}
      {verification && (
        <section className="panel" role="status">
          <h2 className="h5 fw-bold">Company verification required</h2>
          <p>
            Your verification status is {verification.toLowerCase()}. Dashboard
            access becomes available after administrator approval.
          </p>
          <a className="btn btn-outline-success" href="#company-profile">
            Review company profile
          </a>
        </section>
      )}
      {!data && !error && !verification && (
        <LoadingState>Loading dashboard…</LoadingState>
      )}
      {data && (
        <>
          <div className="row g-3 mt-1">
            {details.cards.map(([key, label, icon]) => (
              <SummaryCard
                href={role === "admin" ? adminLinks[key] : undefined}
                key={key}
                icon={icon}
                label={label}
                value={number(data.work?.[key] ?? data[key])}
              />
            ))}
          </div>
          {data.warranties && <section className="panel my-3">
            <h2><a href={location.hash.replace("dashboard","warranties")}>Warranty coverage</a></h2>
            {data.warranties.active} active · {data.warranties.expiringWithin30Days} expiring within 30 days · {data.warranties.expired} expired
            {data.claims?.openClaims != null && <div><a href={location.hash.replace("dashboard","warranties/claims")}>{data.claims.openClaims} open claims</a> · {data.claims.overdue} overdue · {data.claims.disputes} disputed</div>}
          </section>}
          <div className="dashboard-notice">
            <Activity size={18} aria-hidden="true" />
            <span>
              {number(data.unreadNotifications)} unread{" "}
              {data.unreadNotifications === 1
                ? "notification"
                : "notifications"}
            </span>
            <a href={inboxRoute(role)}>Open inbox →</a>
          </div>
          {role === "admin" ? (
            <AdminDetails data={data} />
          ) : (
            <CustomerCompanyDetails data={data} role={role} />
          )}
        </>
      )}
    </main>
  );
}
