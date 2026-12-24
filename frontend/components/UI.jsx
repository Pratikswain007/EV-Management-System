import React from "react";
import { Inbox, CircleAlert } from "lucide-react";
export function PageHeader({ children }) {
  return <h1 className="page-heading">{children}</h1>;
}
export function SummaryCard({ label, value, icon: Icon }) {
  return (
    <div className="col-6 col-md-3">
      <div className="metric">
        <Icon aria-hidden="true" size={20} />
        <span>{label}</span>
        <strong>{value}</strong>
      </div>
    </div>
  );
}
export function StatusBadge({ status }) {
  const tone =
    {
      PENDING: "warning",
      ACCEPTED: "primary",
      REJECTED: "danger",
      SCHEDULED: "info",
      IN_PROGRESS: "primary",
      COMPLETED: "success",
      ACTIVE: "success",
      VERIFIED: "success",
      SUSPENDED: "danger",
    }[status] || "secondary";
  return (
    <span
      className={
        "badge rounded-pill bg-" + tone + "-subtle text-" + tone + "-emphasis"
      }
    >
      {status?.replaceAll("_", " ").toLowerCase() || "Unknown"}
    </span>
  );
}
export function LoadingState({ children }) {
  return (
    <div className="feedback" role="status">
      <span aria-hidden="true" className="spinner-border spinner-border-sm" />
      {children}
    </div>
  );
}
export function EmptyState({ children }) {
  return (
    <div className="panel feedback" role="status">
      <Inbox aria-hidden="true" />
      {children}
    </div>
  );
}
export function ErrorState({ children, retry }) {
  return (
    <div
      role="alert"
      className="alert alert-danger d-flex align-items-center flex-wrap gap-2 mt-3"
    >
      <CircleAlert size={18} aria-hidden="true" />
      {children}
      {retry && (
        <button
          type="button"
          className="btn btn-outline-danger ms-auto"
          onClick={retry}
        >
          Retry
        </button>
      )}
    </div>
  );
}
