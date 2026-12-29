export const statuses = [
  "OPEN",
  "ASSIGNED",
  "IN_PROGRESS",
  "WAITING_FOR_CUSTOMER",
  "ESCALATED",
  "RESOLVED",
  "CLOSED",
  "REOPENED",
];
export const categories = [
  "INSTALLATION",
  "TECHNICIAN",
  "SCHEDULING",
  "QUOTATION",
  "TECHNICAL",
  "PAYMENT",
  "REFUND",
  "COMPANY_COMPLAINT",
  "GENERAL",
];
export const colors = {
  LOW: "success",
  MEDIUM: "primary",
  HIGH: "warning",
  CRITICAL: "danger",
};
export function label(value) {
  return value
    ?.toLowerCase()
    .replaceAll("_", " ")
    .replace(/^./, (s) => s.toUpperCase());
}
export function date(value) {
  return new Date(value.endsWith("Z") ? value : value + "Z").toLocaleString();
}
export function actions(role, status) {
  const choices = [];
  if (["CLOSED", "RESOLVED"].includes(status)) {
    if (role === "customer" && status === "RESOLVED") choices.push("confirm");
    if (role !== "company") choices.push("reopen");
  } else {
    choices.push("messages");
    if (role !== "customer") choices.push("notes", "resolve");
    if (status !== "ESCALATED") choices.push("escalate");
  }
  if (role === "admin") choices.push("assign", "priority");
  return choices;
}
