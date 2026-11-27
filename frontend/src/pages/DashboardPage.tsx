import { useEffect, useState } from "react";
import { ApiError, getJson } from "../api/http";
import type { TimesheetReport } from "../api/types";
import type { CurrentUser } from "../api/auth";
import { getWeekRange } from "../utils/dates";

interface DashboardPageProps {
  user: CurrentUser;
  refreshKey: number;
  onSessionExpired: () => void;
}

function DashboardPage({ user, refreshKey, onSessionExpired }: DashboardPageProps) {
  const week = getWeekRange(new Date());
  const query = new URLSearchParams({
    date_from: week.dateFrom,
    date_to: week.dateTo,
  });
  const endpoint = `/api/reports/timesheets?${query.toString()}`;
  const [report, setReport] = useState<TimesheetReport | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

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
          setErrorMessage(error instanceof Error ? error.message : "Dashboard tidak dapat dimuat.");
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

  const projectTotals = new Map<number, { name: string; minutes: number }>();
  for (const item of report?.items ?? []) {
    const total = projectTotals.get(item.projectId) ?? { name: item.projectName, minutes: 0 };
    total.minutes += item.totalDurationMinutes;
    projectTotals.set(item.projectId, total);
  }
  const projects = [...projectTotals.entries()]
    .map(([id, value]) => ({ id, ...value }))
    .sort((left, right) => right.minutes - left.minutes);
  const maximumMinutes = Math.max(0, ...projects.map((project) => project.minutes));

  return (
    <section className="workspace-content">
      <div className="page-heading">
        <div>
          <h1>Dashboard</h1>
          <p>
            {user.role === "ADMIN"
              ? "Ringkasan minggu ini untuk seluruh pengguna."
              : "Ringkasan waktu kerja Anda minggu ini."}
          </p>
          <small className="workspace-muted">{week.dateFrom} — {week.dateTo}</small>
        </div>
      </div>

      {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
      <div className="dashboard-totals" aria-live="polite">
        <div className="dashboard-card">
          <span>Total jam minggu ini</span>
          <strong>{report?.totalDurationFormatted ?? (isLoading ? "…" : "—")}</strong>
          <small>{report ? `${report.totalDurationMinutes} menit` : "Dari rekap timesheet"}</small>
        </div>
        <div className="dashboard-card">
          <span>Jumlah entri</span>
          <strong>{report?.totalEntries ?? (isLoading ? "…" : "—")}</strong>
          <small>Minggu berjalan</small>
        </div>
      </div>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Distribusi per project</h2>
        </div>
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat dashboard...</p>
        ) : report && projects.length > 0 ? (
          <div className="dashboard-projects">
            {projects.map((project) => {
              const percentage = maximumMinutes > 0 ? (project.minutes / maximumMinutes) * 100 : 0;
              return (
                <div className="dashboard-project" key={project.id}>
                  <div className="dashboard-project-label">
                    <span>{project.name}</span>
                    <strong>{project.minutes} menit</strong>
                  </div>
                  <div
                    className="dashboard-bar-track"
                    role="img"
                    aria-label={`${project.name}: ${project.minutes} menit`}
                  >
                    <span style={{ width: `${percentage}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        ) : report ? (
          <p className="workspace-muted">Belum ada waktu tercatat minggu ini.</p>
        ) : (
          <p className="workspace-muted">Distribusi belum tersedia karena rekap gagal dimuat.</p>
        )}
      </section>
    </section>
  );
}

export default DashboardPage;
