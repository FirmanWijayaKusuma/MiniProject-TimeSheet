import { useEffect, useState } from "react";
import { ApiError, getJson } from "../api/http";
import type { AppUser, Project } from "../api/types";
import type { CurrentUser } from "../api/auth";
import DashboardPage from "../pages/DashboardPage";
import ProjectManagementPage from "../pages/ProjectManagementPage";
import ReportsPage from "../pages/ReportsPage";
import TimerPanel from "../pages/TimerPanel";
import TimesheetsPage from "../pages/TimesheetsPage";
import UserManagementPage from "../pages/UserManagementPage";
import WeeklyPage from "../pages/WeeklyPage";
import "./Workspace.css";

type WorkspacePage = "dashboard" | "weekly" | "timesheets" | "reports" | "users" | "projects";

interface WorkspaceProps {
  user: CurrentUser;
  logoutError: string | null;
  onLogout: () => Promise<void>;
  onSessionExpired: () => void;
  onCurrentUserChange: (user: CurrentUser) => void;
}

function Workspace({
  user,
  logoutError,
  onLogout,
  onSessionExpired,
  onCurrentUserChange,
}: WorkspaceProps) {
  const [page, setPage] = useState<WorkspacePage>("timesheets");
  const [projects, setProjects] = useState<Project[]>([]);
  const [users, setUsers] = useState<AppUser[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [refreshKey, setRefreshKey] = useState(0);
  const [projectRefreshKey, setProjectRefreshKey] = useState(0);

  useEffect(() => {
    let active = true;

    async function loadOptions() {
      try {
        const activeProjects = await getJson<Project[]>("/api/projects");
        const allUsers = user.role === "ADMIN"
          ? await getJson<AppUser[]>("/api/users")
          : [];

        if (active) {
          setProjects(activeProjects);
          setUsers(allUsers);
        }
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setLoadError(
            error instanceof Error ? error.message : "Data awal tidak dapat dimuat.",
          );
        }
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    void loadOptions();
    return () => {
      active = false;
    };
  }, [onSessionExpired, user.role]);

  useEffect(() => {
    if (projectRefreshKey === 0) return;
    let active = true;

    getJson<Project[]>("/api/projects")
      .then((activeProjects) => {
        if (active) {
          setProjects(activeProjects);
          setLoadError(null);
        }
      })
      .catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setLoadError(error instanceof Error ? error.message : "Daftar project tidak dapat dimuat.");
        }
      });

    return () => {
      active = false;
    };
  }, [onSessionExpired, projectRefreshKey]);

  return (
    <div className="workspace-shell">
      <header className="workspace-header">
        <a className="workspace-brand" href="/" aria-label="Initimesheet">
          <span className="brand-mark" aria-hidden="true">i</span>
          <span>Initimesheet</span>
        </a>

        <nav className="workspace-nav" aria-label="Navigasi utama">
          <button
            className={page === "dashboard" ? "active" : ""}
            type="button"
            onClick={() => setPage("dashboard")}
          >
            Dashboard
          </button>
          <button
            className={page === "weekly" ? "active" : ""}
            type="button"
            onClick={() => setPage("weekly")}
          >
            Mingguan
          </button>
          <button
            className={page === "timesheets" ? "active" : ""}
            type="button"
            onClick={() => setPage("timesheets")}
          >
            Timesheet
          </button>
          <button
            className={page === "reports" ? "active" : ""}
            type="button"
            onClick={() => setPage("reports")}
          >
            Rekap
          </button>
          {user.role === "ADMIN" && (
            <button
              className={page === "users" ? "active" : ""}
              type="button"
              onClick={() => setPage("users")}
            >
              Pengguna
            </button>
          )}
          {user.role === "ADMIN" && (
            <button
              className={page === "projects" ? "active" : ""}
              type="button"
              onClick={() => setPage("projects")}
            >
              Project
            </button>
          )}
        </nav>

        <div className="workspace-account">
          <div className="workspace-account-info">
            <span>{user.name}</span>
            <small>{user.role}</small>
          </div>
          <button className="secondary-button" type="button" onClick={() => void onLogout()}>
            Keluar
          </button>
        </div>
      </header>

      <main className="workspace-main">
        {logoutError && <p className="workspace-alert" role="alert">{logoutError}</p>}
        {loadError && <p className="workspace-alert" role="alert">{loadError}</p>}
        <TimerPanel
          projects={projects}
          onSessionExpired={onSessionExpired}
          onSaved={() => setRefreshKey((current) => current + 1)}
        />
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat data...</p>
        ) : page === "dashboard" ? (
          <DashboardPage
            user={user}
            refreshKey={refreshKey}
            onSessionExpired={onSessionExpired}
          />
        ) : page === "weekly" ? (
          <WeeklyPage
            user={user}
            projects={projects}
            refreshKey={refreshKey}
            onSessionExpired={onSessionExpired}
          />
        ) : page === "timesheets" ? (
          <TimesheetsPage
            user={user}
            projects={projects}
            refreshKey={refreshKey}
            onSessionExpired={onSessionExpired}
          />
        ) : page === "reports" ? (
          <ReportsPage
            user={user}
            projects={projects}
            users={users}
            refreshKey={refreshKey}
            onSessionExpired={onSessionExpired}
          />
        ) : page === "projects" && user.role === "ADMIN" ? (
          <ProjectManagementPage
            onSessionExpired={onSessionExpired}
            onProjectsChanged={() => setProjectRefreshKey((current) => current + 1)}
          />
        ) : user.role === "ADMIN" ? (
          <UserManagementPage
            user={user}
            onCurrentUserChange={onCurrentUserChange}
            onSessionExpired={onSessionExpired}
          />
        ) : (
          <TimesheetsPage
            user={user}
            projects={projects}
            refreshKey={refreshKey}
            onSessionExpired={onSessionExpired}
          />
        )}
      </main>
    </div>
  );
}

export default Workspace;
