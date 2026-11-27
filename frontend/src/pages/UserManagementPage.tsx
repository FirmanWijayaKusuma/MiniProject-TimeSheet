import { useEffect, useState, type FormEvent } from "react";
import { ApiError, getJson, sendJson } from "../api/http";
import type { CurrentUser, UserRole } from "../api/auth";
import type { AppUser } from "../api/types";

interface UserDraft {
  name: string;
  email: string;
  password: string;
  role: UserRole;
}

interface UpdateUserDraft extends UserDraft {
  active: boolean;
}

type UserField = keyof UserDraft;
type UpdateUserField = keyof UpdateUserDraft;
type FieldErrors<T extends string> = Partial<Record<T, string>>;

const EMPTY_DRAFT: UserDraft = {
  name: "",
  email: "",
  password: "",
  role: "USER",
};

function isValidEmail(email: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

function isUserRole(value: string): value is UserRole {
  return value === "USER" || value === "ADMIN";
}

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "Permintaan tidak dapat diproses.";
}

function UserManagementPage({
  user,
  onCurrentUserChange,
  onSessionExpired,
}: {
  user: CurrentUser;
  onCurrentUserChange: (user: CurrentUser) => void;
  onSessionExpired: () => void;
}) {
  const [users, setUsers] = useState<AppUser[]>([]);
  const [reloadIndex, setReloadIndex] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [createDraft, setCreateDraft] = useState<UserDraft>(EMPTY_DRAFT);
  const [createErrors, setCreateErrors] = useState<FieldErrors<UserField>>({});
  const [editingUserId, setEditingUserId] = useState<number | null>(null);
  const [updateDraft, setUpdateDraft] = useState<UpdateUserDraft | null>(null);
  const [updateErrors, setUpdateErrors] = useState<FieldErrors<UpdateUserField>>({});
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setIsLoading(true);
    setErrorMessage(null);

    getJson<AppUser[]>("/api/users")
      .then((response) => {
        if (active) setUsers(response);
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

  function validateDraft(draft: UserDraft, includePassword: boolean): FieldErrors<UserField> {
    const errors: FieldErrors<UserField> = {};
    if (!draft.name.trim()) errors.name = "Nama wajib diisi.";
    if (!isValidEmail(draft.email.trim())) errors.email = "Masukkan email yang valid.";
    if (includePassword && draft.password.length < 8) {
      errors.password = "Password minimal 8 karakter.";
    } else if (draft.password.length > 72) {
      errors.password = "Password maksimal 72 karakter.";
    }
    return errors;
  }

  async function createUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const errors = validateDraft(createDraft, true);
    setCreateErrors(errors);
    setErrorMessage(null);
    setNotice(null);
    if (Object.keys(errors).length > 0) return;

    setIsSaving(true);
    try {
      await sendJson<AppUser>("/api/users", "POST", {
        name: createDraft.name.trim(),
        email: createDraft.email.trim(),
        password: createDraft.password,
        role: createDraft.role,
      });
      setCreateDraft(EMPTY_DRAFT);
      setCreateErrors({});
      setNotice("Akun berhasil dibuat.");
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

  function startEditing(user: AppUser) {
    setEditingUserId(user.id);
    setUpdateDraft({
      name: user.name,
      email: user.email,
      password: "",
      role: user.role,
      active: user.active,
    });
    setUpdateErrors({});
    setErrorMessage(null);
    setNotice(null);
  }

  function cancelEditing() {
    setEditingUserId(null);
    setUpdateDraft(null);
    setUpdateErrors({});
  }

  async function updateUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (editingUserId === null || !updateDraft) return;

    const errors = validateDraft(updateDraft, false);
    setUpdateErrors(errors);
    setErrorMessage(null);
    setNotice(null);
    if (Object.keys(errors).length > 0) return;

    const requestBody: {
      name: string;
      email: string;
      role: UserRole;
      active: boolean;
      password?: string;
    } = {
      name: updateDraft.name.trim(),
      email: updateDraft.email.trim(),
      role: updateDraft.role,
      active: updateDraft.active,
    };
    if (updateDraft.password) requestBody.password = updateDraft.password;

    setIsSaving(true);
    try {
      const updatedUser = await sendJson<AppUser>(
        `/api/users/${editingUserId}`,
        "PATCH",
        requestBody,
      );
      setNotice("Akun berhasil diperbarui.");
      cancelEditing();
      setReloadIndex((current) => current + 1);
      if (updatedUser.id === user.id) {
        if (!updatedUser.active) {
          onSessionExpired();
        } else {
          onCurrentUserChange({
            id: updatedUser.id,
            name: updatedUser.name,
            email: updatedUser.email,
            role: updatedUser.role,
          });
        }
      }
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

  function updateCreateField<K extends UserField>(field: K, value: UserDraft[K]) {
    setCreateDraft((current) => ({ ...current, [field]: value }));
    setCreateErrors((current) => ({ ...current, [field]: undefined }));
  }

  function updateEditField<K extends UpdateUserField>(field: K, value: UpdateUserDraft[K]) {
    setUpdateDraft((current) => current ? { ...current, [field]: value } : current);
    setUpdateErrors((current) => ({ ...current, [field]: undefined }));
  }

  return (
    <section className="workspace-content">
      <div className="page-heading">
        <div>
          <h1>Manajemen pengguna</h1>
          <p>Buat akun, ubah role, atau nonaktifkan akses pengguna.</p>
        </div>
      </div>

      {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
      {notice && <p className="workspace-notice" role="status">{notice}</p>}

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Buat akun</h2>
        </div>
        <form className="form-grid user-form" noValidate onSubmit={(event) => void createUser(event)}>
          <div className="field">
            <label htmlFor="create-user-name">Nama</label>
            <input
              id="create-user-name"
              required
              maxLength={150}
              value={createDraft.name}
              aria-invalid={Boolean(createErrors.name)}
              aria-describedby={createErrors.name ? "create-user-name-error" : undefined}
              onChange={(event) => updateCreateField("name", event.target.value)}
            />
            {createErrors.name && <small className="field-error" id="create-user-name-error">{createErrors.name}</small>}
          </div>
          <div className="field">
            <label htmlFor="create-user-email">Email</label>
            <input
              id="create-user-email"
              type="email"
              required
              maxLength={255}
              value={createDraft.email}
              aria-invalid={Boolean(createErrors.email)}
              aria-describedby={createErrors.email ? "create-user-email-error" : undefined}
              onChange={(event) => updateCreateField("email", event.target.value)}
            />
            {createErrors.email && <small className="field-error" id="create-user-email-error">{createErrors.email}</small>}
          </div>
          <div className="field">
            <label htmlFor="create-user-password">Password awal</label>
            <input
              id="create-user-password"
              type="password"
              required
              minLength={8}
              maxLength={72}
              autoComplete="new-password"
              value={createDraft.password}
              aria-invalid={Boolean(createErrors.password)}
              aria-describedby={createErrors.password ? "create-user-password-error" : undefined}
              onChange={(event) => updateCreateField("password", event.target.value)}
            />
            {createErrors.password && <small className="field-error" id="create-user-password-error">{createErrors.password}</small>}
          </div>
          <div className="field">
            <label htmlFor="create-user-role">Role</label>
            <select
              id="create-user-role"
              value={createDraft.role}
              onChange={(event) => {
                if (isUserRole(event.target.value)) {
                  updateCreateField("role", event.target.value);
                }
              }}
            >
              <option value="USER">USER</option>
              <option value="ADMIN">ADMIN</option>
            </select>
          </div>
          <div className="filter-actions user-form-actions">
            <button className="primary-button" type="submit" disabled={isSaving}>
              {isSaving ? "Menyimpan..." : "Buat akun"}
            </button>
          </div>
        </form>
      </section>

      <section className="workspace-panel">
        <div className="panel-heading">
          <h2>Daftar pengguna</h2>
          <span className="workspace-muted">{users.length} akun</span>
        </div>
        {isLoading ? (
          <p className="workspace-muted" role="status">Memuat pengguna...</p>
        ) : (
          <div className="table-scroll">
            <table className="workspace-table">
              <thead>
                <tr>
                  <th>Nama</th>
                  <th>Email</th>
                  <th>Role</th>
                  <th>Status</th>
                  <th>Aksi</th>
                </tr>
              </thead>
              <tbody>
                {users.map((listedUser) => (
                  <tr key={listedUser.id}>
                    <td>{listedUser.name}</td>
                    <td>{listedUser.email}</td>
                    <td>{listedUser.role}</td>
                    <td>{listedUser.active ? "Aktif" : "Nonaktif"}</td>
                    <td>
                      <div className="row-actions">
                        <button type="button" onClick={() => startEditing(listedUser)}>Ubah</button>
                      </div>
                    </td>
                  </tr>
                ))}
                {users.length === 0 && (
                  <tr>
                    <td colSpan={5} className="empty-row">Belum ada akun.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {updateDraft && (
        <section className="workspace-panel">
          <div className="panel-heading">
            <h2>Ubah akun</h2>
          </div>
          <form className="form-grid user-form" noValidate onSubmit={(event) => void updateUser(event)}>
            <div className="field">
              <label htmlFor="edit-user-name">Nama</label>
              <input
                id="edit-user-name"
                required
                maxLength={150}
                value={updateDraft.name}
                aria-invalid={Boolean(updateErrors.name)}
                aria-describedby={updateErrors.name ? "edit-user-name-error" : undefined}
                onChange={(event) => updateEditField("name", event.target.value)}
              />
              {updateErrors.name && <small className="field-error" id="edit-user-name-error">{updateErrors.name}</small>}
            </div>
            <div className="field">
              <label htmlFor="edit-user-email">Email</label>
              <input
                id="edit-user-email"
                type="email"
                required
                maxLength={255}
                value={updateDraft.email}
                aria-invalid={Boolean(updateErrors.email)}
                aria-describedby={updateErrors.email ? "edit-user-email-error" : undefined}
                onChange={(event) => updateEditField("email", event.target.value)}
              />
              {updateErrors.email && <small className="field-error" id="edit-user-email-error">{updateErrors.email}</small>}
            </div>
            <div className="field">
              <label htmlFor="edit-user-password">Password baru (opsional)</label>
              <input
                id="edit-user-password"
                type="password"
                minLength={8}
                maxLength={72}
                autoComplete="new-password"
                value={updateDraft.password}
                aria-invalid={Boolean(updateErrors.password)}
                aria-describedby={updateErrors.password ? "edit-user-password-error" : undefined}
                onChange={(event) => updateEditField("password", event.target.value)}
              />
              {updateErrors.password && <small className="field-error" id="edit-user-password-error">{updateErrors.password}</small>}
            </div>
            <div className="field">
              <label htmlFor="edit-user-role">Role</label>
              <select
                id="edit-user-role"
                value={updateDraft.role}
                onChange={(event) => {
                  if (isUserRole(event.target.value)) {
                    updateEditField("role", event.target.value);
                  }
                }}
              >
                <option value="USER">USER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
            </div>
            <label className="user-active-toggle" htmlFor="edit-user-active">
              <input
                id="edit-user-active"
                type="checkbox"
                checked={updateDraft.active}
                onChange={(event) => updateEditField("active", event.target.checked)}
              />
              Akun aktif
            </label>
            <div className="filter-actions user-form-actions">
              <button className="secondary-button" type="button" onClick={cancelEditing}>
                Batal
              </button>
              <button className="primary-button" type="submit" disabled={isSaving}>
                {isSaving ? "Menyimpan..." : "Simpan perubahan"}
              </button>
            </div>
          </form>
        </section>
      )}
    </section>
  );
}

export default UserManagementPage;
