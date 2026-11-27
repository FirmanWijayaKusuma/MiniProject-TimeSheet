import { useEffect, useState, type FormEvent } from "react";
import { ApiError, deleteResource, getJson, sendJson } from "../api/http";
import type { PageResponse, Project, Timesheet } from "../api/types";
import type { CurrentUser } from "../api/auth";

interface TimesheetsPageProps {
  user: CurrentUser;
  projects: Project[];
  refreshKey: number;
  onSessionExpired: () => void;
}

interface TimesheetDraft {
  projectId: string;
  workDate: string;
  activity: string;
  durationMinutes: string;
  notes: string;
}

interface TimesheetFilters {
  dateFrom: string;
  dateTo: string;
  projectId: string;
}

type TimesheetField = keyof TimesheetDraft;

const PAGE_SIZE = 20;

function today(): string {
  const date = new Date();
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function emptyDraft(projectId = ""): TimesheetDraft {
  return {
    projectId,
    workDate: today(),
    activity: "",
    durationMinutes: "",
    notes: "",
  };
}

function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const remainingMinutes = minutes % 60;
  return hours > 0 ? `${hours} jam ${remainingMinutes} menit` : `${remainingMinutes} menit`;
}

function formatDate(value: string): string {
  return new Date(`${value}T00:00:00`).toLocaleDateString("id-ID");
}

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "Permintaan tidak dapat diproses.";
}

function TimesheetsPage({ user, projects, refreshKey, onSessionExpired }: TimesheetsPageProps) {
  const [draft, setDraft] = useState<TimesheetDraft>(() => emptyDraft());
  const [editingId, setEditingId] = useState<number | null>(null);
  const [pendingFilters, setPendingFilters] = useState<TimesheetFilters>({
    dateFrom: "",
    dateTo: "",
    projectId: "",
  });
  const [filters, setFilters] = useState<TimesheetFilters>({
    dateFrom: "",
    dateTo: "",
    projectId: "",
  });
  const [page, setPage] = useState(0);
  const [reloadIndex, setReloadIndex] = useState(0);
  const [result, setResult] = useState<PageResponse<Timesheet> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<TimesheetField, string>>>({});
  const [listError, setListError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const query = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
  if (filters.dateFrom) query.set("date_from", filters.dateFrom);
  if (filters.dateTo) query.set("date_to", filters.dateTo);
  if (filters.projectId) query.set("project_id", filters.projectId);
  const queryString = query.toString();

  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    setIsLoading(true);
    setListError(null);

    getJson<PageResponse<Timesheet>>(`/api/timesheets?${queryString}`, controller.signal)
      .then((response) => {
        if (active) setResult(response);
      })
      .catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setListError(getErrorMessage(error));
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [onSessionExpired, queryString, refreshKey, reloadIndex]);

  useEffect(() => {
    if (!draft.projectId && projects.length > 0) {
      setDraft((current) => ({ ...current, projectId: String(projects[0].id) }));
    }
  }, [draft.projectId, projects]);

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
    setErrorMessage(null);
    setPage(0);
    setFilters(pendingFilters);
  }

  function clearFilters() {
    const emptyFilters = { dateFrom: "", dateTo: "", projectId: "" };
    setPendingFilters(emptyFilters);
    setFilters(emptyFilters);
    setPage(0);
  }

  function startEditing(timesheet: Timesheet) {
    setEditingId(timesheet.id);
    setDraft({
      projectId: String(timesheet.projectId),
      workDate: timesheet.workDate,
      activity: timesheet.activity,
      durationMinutes: String(timesheet.durationMinutes),
      notes: timesheet.notes ?? "",
    });
    setNotice(null);
    setErrorMessage(null);
    setFieldErrors({});
  }

  function cancelEditing() {
    setEditingId(null);
    setDraft(emptyDraft(projects[0] ? String(projects[0].id) : ""));
    setErrorMessage(null);
    setFieldErrors({});
  }

  async function saveTimesheet(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const durationMinutes = Number(draft.durationMinutes);
    const nextFieldErrors: Partial<Record<TimesheetField, string>> = {};
    if (!draft.projectId) nextFieldErrors.projectId = "Pilih project.";
    if (!draft.workDate) nextFieldErrors.workDate = "Isi tanggal kerja.";
    if (!draft.activity.trim()) nextFieldErrors.activity = "Isi aktivitas.";
    if (!Number.isInteger(durationMinutes) || durationMinutes <= 0) {
      nextFieldErrors.durationMinutes = "Masukkan durasi berupa bilangan menit positif.";
    }

    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setErrorMessage(null);
      return;
    }

    setIsSaving(true);
    setFieldErrors({});
    setErrorMessage(null);
    setNotice(null);
    const body = {
      projectId: Number(draft.projectId),
      workDate: draft.workDate,
      activity: draft.activity.trim(),
      durationMinutes,
      notes: draft.notes.trim() || null,
    };

    try {
      if (editingId === null) {
        await sendJson<Timesheet>("/api/timesheets", "POST", body);
        setNotice("Timesheet berhasil ditambahkan.");
      } else {
        await sendJson<Timesheet>(`/api/timesheets/${editingId}`, "PUT", body);
        setNotice("Timesheet berhasil diperbarui.");
      }
      setDraft(emptyDraft(projects[0] ? String(projects[0].id) : ""));
      setEditingId(null);
      setFieldErrors({});
      setReloadIndex((current) => current + 1);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        onSessionExpired();
      } else {
        setErrorMessage(getErrorMessage(error));
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function removeTimesheet(timesheet: Timesheet) {
    if (!window.confirm(`Hapus timesheet "${timesheet.activity}"?`)) {
      return;
    }

    setErrorMessage(null);
    setNotice(null);
    try {
      await deleteResource(`/api/timesheets/${timesheet.id}`);
      setNotice("Timesheet berhasil dihapus.");
      setReloadIndex((current) => current + 1);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        onSessionExpired();
      } else {
        setErrorMessage(getErrorMessage(error));
      }
    }
  }

  return (
    <section className="workspace-content">
      <div className="page-heading">
        <div>
          <h1>Timesheet</h1>
          <p>Catat dan tinjau waktu kerja.</p>
        </div>
      </div>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>{editingId === null ? "Tambah timesheet" : "Ubah timesheet"}</h2>
        </div>
        <form
          className="timesheet-form"
          noValidate
          onSubmit={(event) => void saveTimesheet(event)}
        >
          <div className="form-grid">
            <div className="field">
              <label htmlFor="timesheet-project">Project</label>
              <select
                id="timesheet-project"
                required
                value={draft.projectId}
                aria-invalid={Boolean(fieldErrors.projectId)}
                aria-describedby={fieldErrors.projectId ? "timesheet-project-error" : undefined}
                onChange={(event) => {
                  setDraft({ ...draft, projectId: event.target.value });
                  setFieldErrors((current) => ({ ...current, projectId: undefined }));
                }}
              >
                <option value="">Pilih project</option>
                {projects.map((project) => (
                  <option key={project.id} value={project.id}>
                    {project.name} ({project.code})
                  </option>
                ))}
              </select>
              {fieldErrors.projectId && (
                <small className="field-error" id="timesheet-project-error" role="alert">
                  {fieldErrors.projectId}
                </small>
              )}
            </div>
            <div className="field">
              <label htmlFor="timesheet-date">Tanggal kerja</label>
              <input
                id="timesheet-date"
                type="date"
                required
                value={draft.workDate}
                aria-invalid={Boolean(fieldErrors.workDate)}
                aria-describedby={fieldErrors.workDate ? "timesheet-date-error" : undefined}
                onChange={(event) => {
                  setDraft({ ...draft, workDate: event.target.value });
                  setFieldErrors((current) => ({ ...current, workDate: undefined }));
                }}
              />
              {fieldErrors.workDate && (
                <small className="field-error" id="timesheet-date-error" role="alert">
                  {fieldErrors.workDate}
                </small>
              )}
            </div>
            <div className="field">
              <label htmlFor="timesheet-duration">Durasi (menit)</label>
              <input
                id="timesheet-duration"
                type="number"
                min="1"
                step="1"
                required
                value={draft.durationMinutes}
                aria-invalid={Boolean(fieldErrors.durationMinutes)}
                aria-describedby={fieldErrors.durationMinutes ? "timesheet-duration-error" : undefined}
                onChange={(event) => {
                  setDraft({ ...draft, durationMinutes: event.target.value });
                  setFieldErrors((current) => ({ ...current, durationMinutes: undefined }));
                }}
                placeholder="Contoh: 60"
              />
              {fieldErrors.durationMinutes && (
                <small className="field-error" id="timesheet-duration-error" role="alert">
                  {fieldErrors.durationMinutes}
                </small>
              )}
            </div>
            <div className="field field-wide">
              <label htmlFor="timesheet-activity">Aktivitas</label>
              <input
                id="timesheet-activity"
                type="text"
                maxLength={255}
                required
                value={draft.activity}
                aria-invalid={Boolean(fieldErrors.activity)}
                aria-describedby={fieldErrors.activity ? "timesheet-activity-error" : undefined}
                onChange={(event) => {
                  setDraft({ ...draft, activity: event.target.value });
                  setFieldErrors((current) => ({ ...current, activity: undefined }));
                }}
                placeholder="Deskripsi pekerjaan"
              />
              {fieldErrors.activity && (
                <small className="field-error" id="timesheet-activity-error" role="alert">
                  {fieldErrors.activity}
                </small>
              )}
            </div>
            <div className="field field-wide">
              <label htmlFor="timesheet-notes">Catatan (opsional)</label>
              <textarea
                id="timesheet-notes"
                rows={2}
                value={draft.notes}
                onChange={(event) => setDraft({ ...draft, notes: event.target.value })}
              />
            </div>
          </div>

          {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
          {notice && <p className="workspace-notice" role="status">{notice}</p>}

          <div className="form-actions">
            {editingId !== null && (
              <button className="secondary-button" type="button" onClick={cancelEditing}>
                Batal
              </button>
            )}
            <button
              className="primary-button"
              type="submit"
              disabled={isSaving || projects.length === 0}
            >
              {isSaving ? "Menyimpan..." : editingId === null ? "Simpan timesheet" : "Simpan perubahan"}
            </button>
          </div>
        </form>
      </section>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Daftar timesheet</h2>
          <span className="workspace-muted">
            {result ? `${result.totalElements} entri` : ""}
          </span>
        </div>

        <form className="filter-form" onSubmit={applyFilters}>
          <div className="field">
            <label htmlFor="filter-date-from">Dari tanggal</label>
            <input
              id="filter-date-from"
              type="date"
              value={pendingFilters.dateFrom}
              onChange={(event) => setPendingFilters({ ...pendingFilters, dateFrom: event.target.value })}
            />
          </div>
          <div className="field">
            <label htmlFor="filter-date-to">Sampai tanggal</label>
            <input
              id="filter-date-to"
              type="date"
              value={pendingFilters.dateTo}
              onChange={(event) => setPendingFilters({ ...pendingFilters, dateTo: event.target.value })}
            />
          </div>
          <div className="field">
            <label htmlFor="filter-project">Project</label>
            <select
              id="filter-project"
              value={pendingFilters.projectId}
              onChange={(event) => setPendingFilters({ ...pendingFilters, projectId: event.target.value })}
            >
              <option value="">Semua project</option>
              {projects.map((project) => (
                <option key={project.id} value={project.id}>{project.name}</option>
              ))}
            </select>
          </div>
          <div className="filter-actions">
            <button className="primary-button" type="submit">Terapkan</button>
            <button className="secondary-button" type="button" onClick={clearFilters}>Reset</button>
          </div>
        </form>

        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat timesheet...</p>
        ) : (
          <>
            {listError && <p className="workspace-alert" role="alert">{listError}</p>}
            <div className="table-scroll">
              <table className="workspace-table">
                <thead>
                  <tr>
                    <th>Tanggal</th>
                    {user.role === "ADMIN" && <th>Pemilik</th>}
                    <th>Project</th>
                    <th>Aktivitas</th>
                    <th>Durasi</th>
                    <th>Aksi</th>
                  </tr>
                </thead>
                <tbody>
                  {result?.content.map((timesheet) => {
                    const isOwner = timesheet.userId === user.id;
                    return (
                      <tr key={timesheet.id}>
                        <td>{formatDate(timesheet.workDate)}</td>
                        {user.role === "ADMIN" && <td>{timesheet.userName}</td>}
                        <td>{timesheet.projectName}</td>
                        <td>
                          <span>{timesheet.activity}</span>
                          {timesheet.notes && <small className="table-note">{timesheet.notes}</small>}
                        </td>
                        <td>{formatDuration(timesheet.durationMinutes)}</td>
                        <td>
                          {isOwner ? (
                            <div className="row-actions">
                              <button type="button" onClick={() => startEditing(timesheet)}>Ubah</button>
                              <button type="button" onClick={() => void removeTimesheet(timesheet)}>Hapus</button>
                            </div>
                          ) : (
                            <span className="workspace-muted">—</span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                  {!isLoading && (result?.content.length ?? 0) === 0 && (
                    <tr>
                      <td colSpan={user.role === "ADMIN" ? 6 : 5} className="empty-row">
                        Belum ada timesheet untuk filter ini.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
            <div className="pagination">
              <span className="workspace-muted">
                Halaman {result ? result.page + 1 : 1} dari {result?.totalPages || 1}
              </span>
              <div className="row-actions">
                <button
                  type="button"
                  disabled={page === 0 || isLoading}
                  onClick={() => setPage((current) => current - 1)}
                >
                  Sebelumnya
                </button>
                <button
                  type="button"
                  disabled={!result || page + 1 >= result.totalPages || isLoading}
                  onClick={() => setPage((current) => current + 1)}
                >
                  Berikutnya
                </button>
              </div>
            </div>
          </>
        )}
      </section>
    </section>
  );
}

export default TimesheetsPage;
