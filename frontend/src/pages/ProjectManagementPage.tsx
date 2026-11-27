import { useEffect, useState, type FormEvent } from "react";
import { ApiError, deleteResource, getJson, sendJson } from "../api/http";
import type { Project } from "../api/types";

interface ProjectDraft {
  code: string;
  name: string;
}

type ProjectField = keyof ProjectDraft;
type FieldErrors = Partial<Record<ProjectField, string>>;

const EMPTY_DRAFT: ProjectDraft = {
  code: "",
  name: "",
};

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "Permintaan tidak dapat diproses.";
}

function ProjectManagementPage({
  onSessionExpired,
  onProjectsChanged,
}: {
  onSessionExpired: () => void;
  onProjectsChanged: () => void;
}) {
  const [projects, setProjects] = useState<Project[]>([]);
  const [reloadIndex, setReloadIndex] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [draft, setDraft] = useState<ProjectDraft>(EMPTY_DRAFT);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [editingProjectId, setEditingProjectId] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setIsLoading(true);
    setErrorMessage(null);

    getJson<Project[]>("/api/projects")
      .then((response) => {
        if (active) setProjects(response);
      })
      .catch((error: unknown) => {
        if (error instanceof ApiError && error.status === 401) {
          onSessionExpired();
        } else if (active) {
          setErrorMessage(getErrorMessage(error));
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [onSessionExpired, reloadIndex]);

  function validateDraft(value: ProjectDraft): FieldErrors {
    const errors: FieldErrors = {};
    if (!/^[A-Z0-9]+(?:-[A-Z0-9]+)*$/.test(value.code.trim())) {
      errors.code = "Gunakan huruf, angka, dan tanda hubung.";
    }
    if (!value.name.trim()) errors.name = "Nama project wajib diisi.";
    return errors;
  }

  function resetForm() {
    setDraft(EMPTY_DRAFT);
    setEditingProjectId(null);
    setFieldErrors({});
  }

  function startEditing(project: Project) {
    setEditingProjectId(project.id);
    setDraft({ code: project.code, name: project.name });
    setFieldErrors({});
    setErrorMessage(null);
    setNotice(null);
  }

  function updateField(field: ProjectField, value: string) {
    setDraft((current) => ({
      ...current,
      [field]: field === "code" ? value.toUpperCase() : value,
    }));
    setFieldErrors((current) => ({ ...current, [field]: undefined }));
  }

  async function saveProject(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const errors = validateDraft(draft);
    setFieldErrors(errors);
    setErrorMessage(null);
    setNotice(null);
    if (Object.keys(errors).length > 0) return;

    setIsSaving(true);
    try {
      const request = {
        code: draft.code.trim(),
        name: draft.name.trim(),
      };
      if (editingProjectId === null) {
        await sendJson<Project>("/api/projects", "POST", request);
        setNotice("Project berhasil ditambahkan.");
      } else {
        await sendJson<Project>(`/api/projects/${editingProjectId}`, "PUT", request);
        setNotice("Project berhasil diperbarui.");
      }
      resetForm();
      setReloadIndex((current) => current + 1);
      onProjectsChanged();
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

  async function deactivateProject(project: Project) {
    const confirmed = window.confirm(
      `Hapus project "${project.name}"? Project tidak akan tersedia untuk entri baru, tetapi histori timesheet tetap disimpan.`,
    );
    if (!confirmed) return;

    setIsSaving(true);
    setErrorMessage(null);
    setNotice(null);
    try {
      await deleteResource(`/api/projects/${project.id}`);
      if (editingProjectId === project.id) resetForm();
      setNotice("Project berhasil dihapus dan histori timesheet tetap tersimpan.");
      setReloadIndex((current) => current + 1);
      onProjectsChanged();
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

  return (
    <section className="workspace-content">
      <div className="page-heading">
        <div>
          <h1>Manajemen project</h1>
          <p>Tambah, ubah, atau hapus project yang tersedia untuk timesheet.</p>
        </div>
      </div>

      {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
      {notice && <p className="workspace-notice" role="status">{notice}</p>}

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>{editingProjectId === null ? "Tambah project" : "Ubah project"}</h2>
        </div>
        <form className="form-grid user-form" noValidate onSubmit={(event) => void saveProject(event)}>
          <div className="field">
            <label htmlFor="project-code">Kode project</label>
            <input
              id="project-code"
              required
              maxLength={50}
              value={draft.code}
              aria-invalid={Boolean(fieldErrors.code)}
              aria-describedby={fieldErrors.code ? "project-code-error" : undefined}
              onChange={(event) => updateField("code", event.target.value)}
            />
            {fieldErrors.code && (
              <small className="field-error" id="project-code-error" role="alert">{fieldErrors.code}</small>
            )}
          </div>
          <div className="field">
            <label htmlFor="project-name">Nama project</label>
            <input
              id="project-name"
              required
              maxLength={150}
              value={draft.name}
              aria-invalid={Boolean(fieldErrors.name)}
              aria-describedby={fieldErrors.name ? "project-name-error" : undefined}
              onChange={(event) => updateField("name", event.target.value)}
            />
            {fieldErrors.name && (
              <small className="field-error" id="project-name-error" role="alert">{fieldErrors.name}</small>
            )}
          </div>
          <div className="filter-actions user-form-actions">
            {editingProjectId !== null && (
              <button className="secondary-button" type="button" onClick={resetForm}>
                Batal
              </button>
            )}
            <button className="primary-button" type="submit" disabled={isSaving}>
              {isSaving ? "Menyimpan..." : editingProjectId === null ? "Tambah project" : "Simpan perubahan"}
            </button>
          </div>
        </form>
      </section>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Daftar project aktif</h2>
          <span className="workspace-muted">{projects.length} project</span>
        </div>
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat project...</p>
        ) : (
          <div className="table-scroll">
            <table className="workspace-table">
              <thead>
                <tr>
                  <th>Kode</th>
                  <th>Nama</th>
                  <th>Aksi</th>
                </tr>
              </thead>
              <tbody>
                {projects.map((project) => (
                  <tr key={project.id}>
                    <td>{project.code}</td>
                    <td>{project.name}</td>
                    <td>
                      <div className="row-actions">
                        <button type="button" onClick={() => startEditing(project)}>Ubah</button>
                        <button
                          type="button"
                          disabled={isSaving}
                          onClick={() => void deactivateProject(project)}
                        >
                          Hapus
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
                {projects.length === 0 && (
                  <tr>
                    <td colSpan={3} className="empty-row">Belum ada project aktif.</td>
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

export default ProjectManagementPage;
