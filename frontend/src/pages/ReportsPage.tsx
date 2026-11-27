import { useEffect, useState, type FormEvent } from "react";
import { ApiError, getJson } from "../api/http";
import type { AppUser, Project, TimesheetReport } from "../api/types";
import type { CurrentUser } from "../api/auth";

interface ReportsPageProps {
  user: CurrentUser;
  projects: Project[];
  users: AppUser[];
  refreshKey: number;
  onSessionExpired: () => void;
}

interface ReportFilters {
  dateFrom: string;
  dateTo: string;
  projectId: string;
  userId: string;
}

function ReportsPage({ user, projects, users, refreshKey, onSessionExpired }: ReportsPageProps) {
  const [pendingFilters, setPendingFilters] = useState<ReportFilters>({
    dateFrom: "",
    dateTo: "",
    projectId: "",
    userId: "",
  });
  const [filters, setFilters] = useState<ReportFilters>({
    dateFrom: "",
    dateTo: "",
    projectId: "",
    userId: "",
  });
  const [report, setReport] = useState<TimesheetReport | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const query = new URLSearchParams();
  if (filters.dateFrom) query.set("date_from", filters.dateFrom);
  if (filters.dateTo) query.set("date_to", filters.dateTo);
  if (filters.projectId) query.set("project_id", filters.projectId);
  if (user.role === "ADMIN" && filters.userId) query.set("user_id", filters.userId);
  const queryString = query.toString();
  const endpoint = queryString
    ? `/api/reports/timesheets?${queryString}`
    : "/api/reports/timesheets";

  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    setIsLoading(true);
    setErrorMessage(null);

    getJson<TimesheetReport>(endpoint, controller.signal)
      .then((response) => {
        if (active) setReport(response);
      })
      .catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setErrorMessage(error instanceof Error ? error.message : "Rekap tidak dapat dimuat.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [endpoint, onSessionExpired, refreshKey]);

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (
      pendingFilters.dateFrom &&
      pendingFilters.dateTo &&
      pendingFilters.dateFrom > pendingFilters.dateTo
    ) {
      setErrorMessage("Tanggal awal harus sebelum atau sama dengan tanggal akhir.");
      return;
    }
    setFilters(pendingFilters);
  }

  function clearFilters() {
    const emptyFilters = { dateFrom: "", dateTo: "", projectId: "", userId: "" };
    setPendingFilters(emptyFilters);
    setFilters(emptyFilters);
  }

  return (
    <section className="workspace-content">
      <div className="page-heading">
        <div>
          <h1>{user.role === "ADMIN" ? "Rekap timesheet" : "Rekap saya"}</h1>
          <p>
            {user.role === "ADMIN"
              ? "Ringkasan waktu berdasarkan pengguna dan project."
              : "Ringkasan waktu kerja Anda berdasarkan project."}
          </p>
        </div>
      </div>

      <section className="workspace-panel">
        <form className="filter-form report-filter-form" onSubmit={applyFilters}>
          <div className="field">
            <label htmlFor="report-date-from">Dari tanggal</label>
            <input
              id="report-date-from"
              type="date"
              value={pendingFilters.dateFrom}
              onChange={(event) => setPendingFilters({ ...pendingFilters, dateFrom: event.target.value })}
            />
          </div>
          <div className="field">
            <label htmlFor="report-date-to">Sampai tanggal</label>
            <input
              id="report-date-to"
              type="date"
              value={pendingFilters.dateTo}
              onChange={(event) => setPendingFilters({ ...pendingFilters, dateTo: event.target.value })}
            />
          </div>
          <div className="field">
            <label htmlFor="report-project">Project</label>
            <select
              id="report-project"
              value={pendingFilters.projectId}
              onChange={(event) => setPendingFilters({ ...pendingFilters, projectId: event.target.value })}
            >
              <option value="">Semua project</option>
              {projects.map((project) => (
                <option key={project.id} value={project.id}>{project.name}</option>
              ))}
            </select>
          </div>
          {user.role === "ADMIN" && (
            <div className="field">
              <label htmlFor="report-user">Pengguna</label>
              <select
                id="report-user"
                value={pendingFilters.userId}
                onChange={(event) => setPendingFilters({ ...pendingFilters, userId: event.target.value })}
              >
                <option value="">Semua pengguna</option>
                {users.map((listedUser) => (
                  <option key={listedUser.id} value={listedUser.id}>
                    {listedUser.name}{listedUser.active ? "" : " (nonaktif)"}
                  </option>
                ))}
              </select>
            </div>
          )}
          <div className="filter-actions">
            <button className="primary-button" type="submit">Terapkan</button>
            <button className="secondary-button" type="button" onClick={clearFilters}>Reset</button>
          </div>
        </form>

        {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}

        <div className="report-totals" aria-live="polite">
          <div className="report-total">
            <span>Jumlah entri</span>
            <strong>{report?.totalEntries ?? 0}</strong>
          </div>
          <div className="report-total">
            <span>Total durasi</span>
            <strong>{report?.totalDurationFormatted ?? "0 jam 0 menit"}</strong>
            <small>{report?.totalDurationMinutes ?? 0} menit</small>
          </div>
        </div>
      </section>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Rincian per project</h2>
        </div>
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat rekap...</p>
        ) : (
          <div className="table-scroll">
            <table className="workspace-table">
              <thead>
                <tr>
                  {user.role === "ADMIN" && <th>Pengguna</th>}
                  <th>Project</th>
                  <th>Jumlah entri</th>
                  <th>Total menit</th>
                  <th>Total durasi</th>
                </tr>
              </thead>
              <tbody>
                {report?.items.map((item) => (
                  <tr key={`${item.userId}-${item.projectId}`}>
                    {user.role === "ADMIN" && <td>{item.userName}</td>}
                    <td>{item.projectName}</td>
                    <td>{item.entryCount}</td>
                    <td>{item.totalDurationMinutes}</td>
                    <td>{item.totalDurationFormatted}</td>
                  </tr>
                ))}
                {!errorMessage && (report?.items.length ?? 0) === 0 && (
                  <tr>
                    <td colSpan={user.role === "ADMIN" ? 5 : 4} className="empty-row">
                      Belum ada data untuk filter ini.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </section>
  );
}

export default ReportsPage;
