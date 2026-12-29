import React, { useState, useEffect } from "react";
import { createRoot } from "react-dom/client";
import {
  Zap,
  ArrowRight,
  Mail,
  LockKeyhole,
  Eye,
  EyeOff,
  LogOut,
} from "lucide-react";
import "@fontsource-variable/manrope";
import "bootstrap/dist/css/bootstrap.min.css";
import "./style.css";
import { request } from "./api";
import Portal from "./Portal";

import Company from "./Company";
import Admin from "./Admin";
import PaymentManagement from "./features/admin/PaymentManagement";
import InstallationTracking from "./features/admin/InstallationTracking";
import RequestDetails from "./RequestDetails";
import { CustomerProfile } from "./Account";
import { Theme, ThemeButton } from "./components/Theme";
import Dashboard from "./Dashboard";
import { PageBoundary } from "./components/UI";
import Billing from "./Billing";
import SupportCenter from "./features/support/SupportCenter";
import WarrantyCenter from "./features/warranties/WarrantyCenter";
import ChargerRegistry from "./features/chargers/ChargerRegistry";
import Notifications, { InboxBell, inboxRoute } from "./Notifications";
function Logo() {
  return (
    <strong className="logo">
      <Zap fill="currentColor" />
      EVMS
    </strong>
  );
}

function Auth({ company, admin, register, login, message }) {
  const isRegister = !admin && register;
  const [visible, show] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event) {
    event.preventDefault();
    const body = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    try {
      const data = await request(register ? "register" : "login", {
        body,
        role: admin ? "admin" : company ? "company" : "customer",
      });
      if (isRegister)
        location.hash = company ? "company-registered" : "registered";
      else if (data.accessToken) login(data.accessToken);
      else throw new Error("Sign-in failed. Please try again.");
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="auth">
      <section className="scene">
        <Logo />
        <div className="pitch">
          {admin
            ? "Manage accounts,"
            : company
              ? "Manage installations,"
              : "Home charging,"}
          <br />
          <span>
            {admin
              ? "from one place."
              : company
                ? "from one place."
                : "made simple."}
          </span>
          <p>
            {admin
              ? "Review customers, companies and verification status."
              : company
                ? "Review requests, issue quotes and plan visits."
                : "Find a verified installer and track your EV charger installation from start to finish."}
          </p>
        </div>
      </section>
      <section className="entry">
        <form onSubmit={submit}>
          <small>
            {admin ? "ADMIN" : company ? "COMPANY" : "CUSTOMER"} PORTAL
          </small>
          <h1>{isRegister ? "Create account" : "Welcome back"}</h1>
          <p>
            {isRegister
              ? "Enter your details to get started."
              : admin
                ? "Sign in to review accounts and verifications."
                : "Sign in to manage your installations."}
          </p>
          {admin && (
            <div className="alert alert-secondary" role="note">
              Admin accounts are provisioned by the system. Use your assigned
              email and password to sign in.
            </div>
          )}
          {message && (
            <div role="status" className="alert alert-info">
              {message}
            </div>
          )}
          {register && (
            <>
              <label>
                {company ? "Company name" : "First name"}
                <input
                  className="form-control"
                  required
                  name={company ? "companyName" : "firstName"}
                  maxLength={company ? 200 : 100}
                  autoComplete={company ? "organization" : "given-name"}
                />
              </label>
              <label>
                Phone number
                <input
                  className="form-control"
                  required
                  type="tel"
                  name="phoneNumber"
                  maxLength="20"
                  autoComplete="tel"
                />
              </label>
            </>
          )}
          <label>
            Email address
            <span className="field">
              <Mail />
              <input
                className="form-control"
                name="email"
                type="email"
                autoComplete="email"
                maxLength="255"
                placeholder="you@example.com"
                required
              />
            </span>
          </label>
          <label htmlFor="password">Password</label>
          <div className="field">
            <LockKeyhole />
            <input
              className="form-control"
              id="password"
              name="password"
              type={visible ? "text" : "password"}
              autoComplete={isRegister ? "new-password" : "current-password"}
              placeholder={
                isRegister ? "At least 8 characters" : "Enter your password"
              }
              required
              minLength={isRegister ? 8 : 1}
              maxLength="128"
            />
            <button
              type="button"
              aria-label={visible ? "Hide password" : "Show password"}
              onClick={() => show(!visible)}
            >
              {visible ? <EyeOff /> : <Eye />}
            </button>
          </div>
          {error && (
            <div role="alert" className="text-danger mt-3">
              {error}
            </div>
          )}
          <button className="btn btn-success w-100 mt-4" disabled={busy}>
            {busy ? "Please wait…" : isRegister ? "Create account" : "Sign in"}{" "}
            <ArrowRight size={19} />
          </button>
          {!admin && (
            <p className="text-center mt-4">
              {isRegister ? "Already have an account?" : "New to EVMS?"}{" "}
              <a
                href={
                  (company ? "#company-" : "#") +
                  (isRegister ? "login" : "register")
                }
              >
                {isRegister ? "Sign in" : "Create an account"}
              </a>
            </p>
          )}
          <p className="text-center">
            <a href={admin || company ? "#login" : "#company-login"}>
              {admin ? "Customer" : company ? "Customer" : "Company"} sign in
            </a>
          </p>
          {!admin && (
            <p className="text-center">
              <a href="#admin-login">Admin sign in</a>
            </p>
          )}
          <div className="text-center"><ThemeButton /></div>
        </form>
      </section>
    </main>
  );
}

function App() {
  const [route, setRoute] = useState(location.hash);
  useEffect(() => {
    const change = () => setRoute(location.hash);
    window.addEventListener("hashchange", change);
    return () => window.removeEventListener("hashchange", change);
  }, []);
  const company = route.startsWith("#company");
  const admin = route.startsWith("#admin");
  const role = admin ? "admin" : company ? "company" : "customer";
  const storage = `evms-${role}-token`;
  useEffect(() => {
    const section = route.slice(1).replace(/^(company|admin)-/, "").split("/")[0];
    const title = section.replaceAll("-", " ") || "Home";
    document.title = title[0].toUpperCase() + title.slice(1) + " | EVMS " + role;
    window.scrollTo(0, 0);
  }, [route, role]);
  return (
    <Theme key={role} role={role}>
      <Session key={storage} storage={storage} role={role} route={route} />
    </Theme>
  );
}
const links = {
  customer: [
    ["dashboard", "Dashboard"],
    ["requests", "My requests"],
    ["invoices", "Invoices"],
    ["installers", "Find installers"],
    ["profile", "My profile"],
    ["support", "Support"],
    ["chargers", "Chargers"],
    ["warranties", "Warranties"],
  ],
  company: [
    ["company-dashboard", "Dashboard"],
    ["company-requests", "Requests"],
    ["company-invoices", "Invoices"],
    ["company-calendar", "Calendar"],
    ["company-technicians", "Technicians"],
    ["company-profile", "Company profile"],
    ["company-support", "Support"],
    ["company-chargers", "Chargers"],
    ["company-warranties", "Warranties"],
  ],
  admin: [
    ["admin-dashboard", "Dashboard"],
    ["admin-companies", "Companies"],
    ["admin-customers", "Customers"],
    ["admin-profile", "Admin profile"],
    ["admin-payments", "Payments"],
    ["admin-tracking", "Tracking"],
    ["admin-support", "Support"],
    ["admin-chargers", "Chargers"],
    ["admin-warranties", "Warranties"],
  ],
};
function Navigation({ role, route, logout, api }) {
  const [open, toggle] = useState(false);
  const trigger = React.useRef(null);
  useEffect(() => toggle(false), [route]);
  function closeOnEscape(event) {
    if (open && event.key === "Escape") {
      toggle(false);
      trigger.current?.focus();
    }
  }
  const entries = links[role];
  const active =
    entries.find(([id]) => route.split("/")[0] === "#" + id);
  return (
    <header className="topbar" onKeyDown={closeOnEscape}
      onBlur={event => {
        if (event.relatedTarget && !event.currentTarget.contains(event.relatedTarget)
          && !event.relatedTarget.closest("dialog")) toggle(false);
      }}>
      <Logo />
      <span className="role-name">{role}</span>
      <button
        className="btn menu-toggle"
        ref={trigger}
        aria-controls="pages"
        aria-expanded={open}
        onClick={() => toggle(!open)}
      >
        {open ? "Close" : "Menu"}
      </button>
      <nav id="pages" aria-label="Portal" className={open ? "expanded" : ""}>
        {entries.map((entry) => (
          <a
            key={entry[0]}
            href={"#" + entry[0]}
            aria-current={entry === active ? "page" : undefined}
            onClick={() => {
              toggle(false);
              if (entry === active) document.getElementById("portal-content")?.focus();
            }}
          >
            {entry[1]}
          </a>
        ))}
        <ThemeButton />
      </nav>
      <InboxBell api={api} role={role} route={route} close={() => toggle(false)} />
      <button className="btn signout" onClick={() => logout()}>
        <LogOut size={17} /> Sign out
      </button>
    </header>
  );
}
function Session({ storage, role, route }) {
  const dashboard = route === "#dashboard" || route === "#company-dashboard" || route === "#admin-dashboard";
  const billing = /^#(company-)?invoices(\/[1-9]\d*)?$/.test(route);
  const PortalView = /^#(company-|admin-)?warranties(\/|$)/.test(route) ? WarrantyCenter
    : /^#(company-|admin-)?chargers(\/[1-9]\d*)?$/.test(route) ? ChargerRegistry
    : /^#(company-|admin-)?support(\/(new|[1-9]\d*))?$/.test(route) ? SupportCenter
    : route === "#admin-tracking" ? InstallationTracking
    : route.split("/")[0] === "#admin-payments" ? PaymentManagement
    : billing ? Billing : route === inboxRoute(role) ? Notifications : dashboard
    ? Dashboard
    : /^#(company-)?requests\/[1-9]\d*$/.test(route)
    ? RequestDetails
    : route === "#profile"
      ? CustomerProfile
      : role === "admin"
        ? Admin
        : role === "company"
          ? Company
          : Portal;
  const [token, setToken] = useState(() => sessionStorage.getItem(storage));
  const content = React.useRef(null);
  useEffect(() => {
    if (token) content.current?.focus({ preventScroll: true });
  }, [route, token]);

  function login(value) {
    sessionStorage.setItem(storage, value);
    setToken(value);
    location.hash =
      role === "admin"
        ? "admin-dashboard"
        : role === "company"
          ? "company-dashboard"
          : "dashboard";
  }
  function logout(expired = false) {
    if (sessionStorage.getItem(storage) !== token) return;
    sessionStorage.removeItem(storage);
    setToken(null);
    location.hash =
      (role === "admin" ? "admin-" : role === "company" ? "company-" : "") +
      (expired ? "expired" : "login");
  }
  if (!token)
    return (
      <Auth
        company={role === "company"}
        admin={role === "admin"}
        key={route}
        register={role !== "admin" && route.endsWith("register")}
        login={login}
        message={
          route.endsWith("registered")
            ? "Account created. Sign in to continue."
            : route.endsWith("expired")
              ? "Session expired. Please sign in again."
              : ""
        }
      />
    );
  async function api(path, options) {
    try {
      return await request(path, { ...options, token, role });
    } catch (e) {
      if (e.status === 401) logout(true);
      throw e;
    }
  }
  return (
    <div className="container py-4">
      <a className="skip-content visually-hidden-focusable" href="#portal-content"
        onClick={event => {
          event.preventDefault();
          content.current?.focus();
          content.current?.scrollIntoView({ block: "start" });
        }}>Skip to content</a>
      <Navigation role={role} route={route} logout={logout} api={api} />
      <div id="portal-content" ref={content} tabIndex={-1} role="group"
        aria-label={role + " portal, " + (route.slice(1).replace(/^(company|admin)-/, "").replace(/[-/]/g, " ") || "home")}>
        <PageBoundary key={route}>
          <PortalView route={route} role={role} api={api} />
        </PageBoundary>
      </div>
    </div>
  );
}
createRoot(document.getElementById("root")).render(<App />);
