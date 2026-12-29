import {
  PageHeader,
  LoadingState,
  EmptyState,
  ErrorState,
  StatusBadge,
} from "./components/UI";
import { PasswordForm } from "./Account";
import React, { useEffect, useState } from "react";

function Pager({ page, setPage, totalPages }) {
  if (!totalPages || totalPages < 2) return null;
  return (
    <nav aria-label="Account pages" className="d-flex gap-3 align-items-center mt-4">
      <button
        className="btn btn-outline-secondary"
        disabled={!page}
        onClick={() => setPage(page - 1)}
      >
        Previous
      </button>
      <span>
        Page {page + 1} of {totalPages}
      </span>
      <button
        className="btn btn-outline-secondary"
        disabled={page + 1 >= totalPages}
        onClick={() => setPage(page + 1)}
      >
        Next
      </button>
    </nav>
  );
}

export default function Admin({ route, api }) {
  const section =
    route === "#admin-customers"
      ? "customers"
      : route === "#admin-profile"
        ? "profile"
        : "companies";
  const [data, setData] = useState(null);
  const [profile, setProfile] = useState(null);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [verificationStatus, setVerificationStatus] = useState(route === "#admin-companies/pending" ? "PENDING" : "");
  const [error, setError] = useState("");
  const [refresh, reload] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError("");
    setData(null);
    const options = { signal: controller.signal };
    const load = async () => {
      try {
        if (section === "profile") {
          setProfile(await api("me", options));
          return;
        }
        const params = new URLSearchParams({ page, size: 10 });
        if (status) params.set("status", status);
        if (section === "companies" && verificationStatus)
          params.set("verificationStatus", verificationStatus);
        const result = await api(`${section}?${params}`, options);
        if (controller.signal.aborted) return;
        const lastPage = Math.max(0, result.page.totalPages - 1);
        if (page > lastPage) {
          setPage(lastPage);
          return;
        }
        setData(result);
      } catch (e) {
        if (!controller.signal.aborted) setError(e.message);
      }
    };
    load();
    return () => controller.abort();
  }, [api, section, page, status, verificationStatus, refresh]);

  async function action(path) {
    setError("");
    try {
      await api(path, { method: "PATCH" });
      reload((value) => value + 1);
    } catch (e) {
      setError(e.message);
    }
  }

  function changeFilter(setter, value) {
    setPage(0);
    setter(value);
  }

  return (
    <main className="portal">
      {error && (
        <ErrorState retry={() => reload((v) => v + 1)}>{error}</ErrorState>
      )}
      {section === "profile" && profile && (
        <section className="panel">
          <small>ADMIN PROFILE</small>
          <PageHeader>{profile.fullName}</PageHeader>
          <p>{profile.email}</p>
          <p>{profile.phoneNumber}</p>
          <p>
            Account status: <strong>{profile.status}</strong>
          </p>
        </section>
      )}
      {section === "profile" && !profile && !error && (
        <LoadingState>Loading profile…</LoadingState>
      )}
      {section === "profile" && profile && (
        <PasswordForm api={api} email={profile.email} />
      )}
      {section !== "profile" && (
        <>
          <div className="d-flex flex-wrap gap-3 align-items-center mb-4">
            <div>
              <small>ADMIN PORTAL</small>
              <PageHeader>
                {section === "companies"
                  ? "Company accounts"
                  : "Customer accounts"}
              </PageHeader>
            </div>
            <select
              className="form-select w-auto"
              aria-label="Account status"
              value={status}
              onChange={(event) => changeFilter(setStatus, event.target.value)}
            >
              <option value="">All account statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="SUSPENDED">Suspended</option>
            </select>
            {section === "companies" && (
              <select
                className="form-select w-auto"
                aria-label="Verification status"
                value={verificationStatus}
                onChange={(event) =>
                  changeFilter(setVerificationStatus, event.target.value)
                }
              >
                <option value="">All verification statuses</option>
                <option value="PENDING">Pending</option>
                <option value="VERIFIED">Verified</option>
                <option value="REJECTED">Rejected</option>
                <option value="SUSPENDED">Suspended</option>
              </select>
            )}
          </div>
          {!data && !error && <LoadingState>Loading accounts…</LoadingState>}
          {data?.content.length === 0 && (
            <EmptyState>No accounts match the selected filters.</EmptyState>
          )}
          {data?.content.map((item) => (
            <article
              className="panel"
              key={section === "companies" ? item.companyId : item.customerId}
            >
              <div className="d-flex justify-content-between gap-3">
                <div>
                  <h2 className="h5 fw-bold">
                    {section === "companies"
                      ? item.companyName
                      : item.firstName +
                        (item.lastName ? ` ${item.lastName}` : "")}
                  </h2>
                  <p className="mb-1">
                    {item.email} · {item.phoneNumber}
                  </p>
                </div>
                <StatusBadge status={item.status} />
              </div>
              {section === "companies" ? (
                <>
                  <p>
                    {item.city}, {item.state} · Verification:{" "}
                    <StatusBadge status={item.verificationStatus} />
                  </p>
                  <p>{item.description}</p>
                  <div className="d-flex gap-2 flex-wrap">
                    {item.verificationStatus === "PENDING" && (
                      <>
                        <button
                          className="btn btn-success"
                          onClick={() =>
                            action(`companies/${item.companyId}/verify`)
                          }
                        >
                          Verify
                        </button>
                        <button
                          className="btn btn-outline-danger"
                          onClick={() =>
                            action(`companies/${item.companyId}/reject`)
                          }
                        >
                          Reject
                        </button>
                      </>
                    )}
                    {item.status === "ACTIVE" &&
                      item.verificationStatus === "VERIFIED" && (
                        <button
                          className="btn btn-outline-warning"
                          onClick={() =>
                            action(`companies/${item.companyId}/suspend`)
                          }
                        >
                          Suspend
                        </button>
                      )}
                  </div>
                </>
              ) : (
                <div className="d-flex gap-2">
                  {item.status === "ACTIVE" ? (
                    <button
                      className="btn btn-outline-warning"
                      onClick={() =>
                        action(`customers/${item.customerId}/suspend`)
                      }
                    >
                      Suspend account
                    </button>
                  ) : (
                    <button
                      className="btn btn-outline-success"
                      onClick={() =>
                        action(`customers/${item.customerId}/activate`)
                      }
                    >
                      Activate account
                    </button>
                  )}
                </div>
              )}
            </article>
          ))}
          {data && (
            <Pager
              page={page}
              setPage={setPage}
              totalPages={data.page?.totalPages}
            />
          )}
        </>
      )}
    </main>
  );
}
