import { useEffect, useState } from "react";
import { ApiError, getJson } from "../api/http";
import type { CurrentUser } from "../api/auth";
import type { PageResponse, Project, Timesheet } from "../api/types";
import { formatDayLabel, getWeekRange, shiftWeek, toLocalDateString } from "../utils/dates";

interface WeeklyPageProps {
  user: CurrentUser;
  projects: Project[];
  refreshKey: number;
  onSessionExpired: () => void;
}

const PAGE_SIZE = 100;

function formatMinutes(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const remaining = minutes % 60;
  return hours > 0 ? `${hours}j ${remaining}m` : `${remaining}m`;
}

function WeeklyPage({ user, projects, refreshKey, onSessionExpired }: WeeklyPageProps) {
  const [weekStart, setWeekStart] = useState(() => shiftWeek(new Date(), 0));
  const week = getWeekRange(weekStart);
  const [timesheets, setTimesheets] = useState<Timesheet[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    setIsLoading(true);
    setErrorMessage(null);

    async function loadWeek() {
      try {
        const allTimesheets: Timesheet[] = [];
        let page = 0;
        let totalPages = 1;
        while (page < totalPages) {
          const query = new URLSearchParams({
            date_from: week.dateFrom,
            date_to: week.dateTo,
            page: String(page),
            size: String(PAGE_SIZE),
          });
          const response = await getJson<PageResponse<Timesheet>>(
            `/api/timesheets?${query.toString()}`,
            controller.signal,
          );
          allTimesheets.push(...response.content);
          totalPages = response.totalPages;
          page += 1;
        }
        if (active) setTimesheets(allTimesheets);
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setErrorMessage(error instanceof Error ? error.message : "Tampilan mingguan tidak dapat dimuat.");
        }
      } finally {
        if (active) setIsLoading(false);
      }
    }

    void loadWeek();
    return () => {
      active = false;
      controller.abort();
    };
  }, [onSessionExpired, refreshKey, week.dateFrom, week.dateTo]);

  const dateKeys = Array.from({ length: 7 }, (_, index) => {
    const date = new Date(`${week.dateFrom}T00:00:00`);
    date.setDate(date.getDate() + index);
    return toLocalDateString(date);
  });
  const projectMap = new Map<number, { name: string; code: string }>();
  for (const project of projects) {
    projectMap.set(project.id, { name: project.name, code: project.code });
  }
  for (const timesheet of timesheets) {
    if (!projectMap.has(timesheet.projectId)) {
      projectMap.set(timesheet.projectId, {
        name: timesheet.projectName,
        code: timesheet.projectCode,
      });
    }
  }

  const projectTotals = new Map<number, Map<string, number>>();
  for (const timesheet of timesheets) {
    const totalsByDate = projectTotals.get(timesheet.projectId) ?? new Map<string, number>();
    totalsByDate.set(
      timesheet.workDate,
      (totalsByDate.get(timesheet.workDate) ?? 0) + timesheet.durationMinutes,
    );
    projectTotals.set(timesheet.projectId, totalsByDate);
  }
  const projectRows = [...projectMap.entries()]
    .map(([id, project]) => ({
      id,
      ...project,
      totals: projectTotals.get(id) ?? new Map<string, number>(),
    }))
    .sort((left, right) => left.name.localeCompare(right.name, "id"));
  const dailyTotals = dateKeys.map((date) =>
    projectRows.reduce((total, project) => total + (project.totals.get(date) ?? 0), 0),
  );
  const weeklyTotal = dailyTotals.reduce((total, minutes) => total + minutes, 0);

  return (
    <section className="workspace-content">
      <div className="page-heading weekly-heading">
        <div>
          <h1>Tampilan mingguan</h1>
          <p>
            {user.role === "ADMIN"
              ? "Waktu gabungan seluruh pengguna per hari dan project."
              : "Waktu tercatat per hari dan project."}
          </p>
        </div>
        <div className="week-controls">
          <button
            className="secondary-button"
            type="button"
            aria-label="Minggu sebelumnya"
            onClick={() => setWeekStart((current) => shiftWeek(current, -1))}
          >
            ←
          </button>
          <strong>{week.dateFrom} — {week.dateTo}</strong>
          <button
            className="secondary-button"
            type="button"
            aria-label="Minggu berikutnya"
            onClick={() => setWeekStart((current) => shiftWeek(current, 1))}
          >
            →
          </button>
          <button
            className="secondary-button"
            type="button"
            onClick={() => setWeekStart(shiftWeek(new Date(), 0))}
          >
            Minggu ini
          </button>
        </div>
      </div>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Ringkasan minggu</h2>
          <strong>{formatMinutes(weeklyTotal)}</strong>
        </div>
        {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat timesheet minggu ini...</p>
        ) : (
          <div className="table-scroll">
            <table className="workspace-table weekly-table">
              <thead>
                <tr>
                  <th>Project</th>
                  {dateKeys.map((date) => <th key={date}>{formatDayLabel(date)}</th>)}
                  <th>Total</th>
                </tr>
              </thead>
              <tbody>
                {projectRows.map((project) => {
                  const total = dateKeys.reduce(
                    (sum, date) => sum + (project.totals.get(date) ?? 0),
                    0,
                  );
                  return (
                    <tr key={project.id}>
                      <td>{project.name}<small className="table-note">{project.code}</small></td>
                      {dateKeys.map((date) => (
                        <td key={date}>{formatMinutes(project.totals.get(date) ?? 0)}</td>
                      ))}
                      <td><strong>{formatMinutes(total)}</strong></td>
                    </tr>
                  );
                })}
                <tr className="weekly-total-row">
                  <th>Total per hari</th>
                  {dailyTotals.map((total, index) => (
                    <td key={dateKeys[index]}><strong>{formatMinutes(total)}</strong></td>
                  ))}
                  <td><strong>{formatMinutes(weeklyTotal)}</strong></td>
                </tr>
                {!errorMessage && projectRows.length === 0 && (
                  <tr>
                    <td colSpan={9} className="empty-row">Belum ada project aktif atau waktu tercatat.</td>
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

export default WeeklyPage;
