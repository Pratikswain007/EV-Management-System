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
function Logo() {
  return (
    <strong className="logo">
      <Zap fill="currentColor" />
      EVMS
    </strong>
  );
}

function Auth({ company, register, login, message }) {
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
        company,
      });
      if (register)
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
          {company ? "Manage installations," : "Home charging,"}
          <br />
          <span>{company ? "from one place." : "made simple."}</span>
          <p>
            {company
              ? "Review requests, issue quotes and plan visits."
              : "Find a verified installer and track your EV charger installation from start to finish."}
          </p>
        </div>
      </section>
      <section className="entry">
        <form onSubmit={submit}>
          <small>{company ? "COMPANY" : "CUSTOMER"} PORTAL</small>
          <h1>{register ? "Create account" : "Welcome back"}</h1>
          <p>
            {register
              ? "Enter your details to get started."
              : "Sign in to manage your installations."}
          </p>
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
              autoComplete={register ? "new-password" : "current-password"}
              placeholder={
                register ? "At least 8 characters" : "Enter your password"
              }
              required
              minLength={register ? 8 : 1}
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
            {busy ? "Please wait…" : register ? "Create account" : "Sign in"}{" "}
            <ArrowRight size={19} />
          </button>
          <p className="text-center mt-4">
            {register ? "Already have an account?" : "New to EVMS?"}{" "}
            <a
              href={
                (company ? "#company-" : "#") +
                (register ? "login" : "register")
              }
            >
              {register ? "Sign in" : "Create an account"}
            </a>
          </p>
          <p className="text-center">
            <a href={company ? "#login" : "#company-login"}>
              {company ? "Customer" : "Company"} sign in
            </a>
          </p>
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
  const storage = company ? "evms-company-token" : "evms-token";
  return (
    <Session key={storage} storage={storage} company={company} route={route} />
  );
}
function Session({ storage, company, route }) {
  const PortalView = company ? Company : Portal;
  const [token, setToken] = useState(() => sessionStorage.getItem(storage));

  function login(value) {
    sessionStorage.setItem(storage, value);
    setToken(value);
    location.hash = company ? "company-requests" : "requests";
  }
  function logout(expired = false) {
    if (sessionStorage.getItem(storage) !== token) return;
    sessionStorage.removeItem(storage);
    setToken(null);
    location.hash =
      (company ? "company-" : "") + (expired ? "expired" : "login");
  }
  if (!token)
    return (
      <Auth
        company={company}
        key={route}
        register={route.endsWith("register")}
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
  return (
    <div className="container py-4">
      <header className="d-flex gap-3 flex-wrap align-items-center mb-5">
        <Logo />
        {company ? (
          <>
            <a href="#company-requests">Requests</a>
            <a href="#company-profile">Company profile</a>
          </>
        ) : (
          <>
            <a href="#requests">My requests</a>
            <a href="#installers">Find installers</a>
          </>
        )}
        <button className="btn ms-auto" onClick={() => logout()}>
          <LogOut size={18} /> Sign out
        </button>
      </header>
      <PortalView
        key={route}
        route={route}
        api={async (path, options) => {
          try {
            return await request(path, { ...options, token, company });
          } catch (e) {
            if (e.status === 401) logout(true);
            throw e;
          }
        }}
      />
    </div>
  );
}
createRoot(document.getElementById("root")).render(<App />);
