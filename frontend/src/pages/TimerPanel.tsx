import { useEffect, useState, type FormEvent } from "react";
import { ApiError, sendJson } from "../api/http";
import type { Project, Timesheet } from "../api/types";
import { toLocalDateString } from "../utils/dates";
import { calculateRoundedMinutes, formatElapsedTime } from "../utils/timer.js";

interface TimerPanelProps {
  projects: Project[];
  onSessionExpired: () => void;
  onSaved: () => void;
}

interface RunningTimer {
  startedAt: number;
  projectId: number;
  activity: string;
  workDate: string;
}

interface TimerEntry {
  projectId: number;
  workDate: string;
  activity: string;
  durationMinutes: number;
}

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "Durasi timer tidak dapat disimpan.";
}

function TimerPanel({ projects, onSessionExpired, onSaved }: TimerPanelProps) {
  const [projectId, setProjectId] = useState("");
  const [activity, setActivity] = useState("");
  const [running, setRunning] = useState<RunningTimer | null>(null);
  const [now, setNow] = useState(Date.now());
  const [pendingEntry, setPendingEntry] = useState<TimerEntry | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!projectId && projects.length > 0) {
      setProjectId(String(projects[0].id));
    }
  }, [projectId, projects]);

  useEffect(() => {
    if (!running) return;
    const intervalId = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(intervalId);
  }, [running]);

  async function saveEntry(entry: TimerEntry) {
    setIsSaving(true);
    setErrorMessage(null);
    setNotice(null);
    try {
      await sendJson<Timesheet>("/api/timesheets", "POST", entry);
      setPendingEntry(null);
      setNotice(`${entry.durationMinutes} menit berhasil disimpan.`);
      onSaved();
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

  function startTimer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!projectId || !activity.trim()) {
      setErrorMessage("Pilih project dan isi aktivitas sebelum memulai timer.");
      return;
    }
    setErrorMessage(null);
    setNotice(null);
    const startedAt = Date.now();
    setNow(startedAt);
    setRunning({
      startedAt,
      projectId: Number(projectId),
      activity: activity.trim(),
      workDate: toLocalDateString(new Date(startedAt)),
    });
  }

  async function stopTimer() {
    if (!running) return;
    const stoppedAt = Date.now();
    const entry: TimerEntry = {
      projectId: running.projectId,
      workDate: running.workDate,
      activity: running.activity,
      durationMinutes: calculateRoundedMinutes(running.startedAt, stoppedAt),
    };
    setRunning(null);
    setPendingEntry(entry);
    await saveEntry(entry);
  }

  const elapsedTime = running ? formatElapsedTime(now - running.startedAt) : null;

  return (
    <section className="workspace-panel timer-panel" aria-labelledby="timer-heading">
      <div className="panel-heading">
        <h2 id="timer-heading">Timer</h2>
        <span className={running ? "timer-status is-running" : "timer-status"}>
          {running ? "Berjalan" : pendingEntry ? "Menunggu penyimpanan" : "Siap"}
        </span>
      </div>
      <form className="timer-form" onSubmit={(event) => void startTimer(event)}>
        <div className="field">
          <label htmlFor="timer-project">Project</label>
          <select
            id="timer-project"
            value={running ? String(running.projectId) : projectId}
            disabled={Boolean(running) || Boolean(pendingEntry)}
            onChange={(event) => setProjectId(event.target.value)}
          >
            <option value="">Pilih project</option>
            {projects.map((project) => (
              <option key={project.id} value={project.id}>{project.name} ({project.code})</option>
            ))}
          </select>
        </div>
        <div className="field timer-activity">
          <label htmlFor="timer-activity">Aktivitas</label>
          <input
            id="timer-activity"
            type="text"
            maxLength={255}
            value={running?.activity ?? activity}
            disabled={Boolean(running) || Boolean(pendingEntry)}
            onChange={(event) => setActivity(event.target.value)}
            placeholder="Deskripsi pekerjaan"
          />
        </div>
        <div className="timer-controls">
          {running ? (
            <>
              <output className="timer-clock" aria-live="off">{elapsedTime}</output>
              <button className="timer-stop-button" type="button" onClick={() => void stopTimer()}>
                Stop dan simpan
              </button>
            </>
          ) : pendingEntry ? (
            <>
              <span className="workspace-muted">{pendingEntry.durationMinutes} menit</span>
              <button
                className="primary-button"
                type="button"
                disabled={isSaving}
                onClick={() => void saveEntry(pendingEntry)}
              >
                {isSaving ? "Menyimpan..." : "Coba simpan lagi"}
              </button>
            </>
          ) : (
            <button
              className="primary-button"
              type="submit"
              disabled={projects.length === 0 || !projectId}
            >
              Start
            </button>
          )}
        </div>
      </form>
      {errorMessage && <p className="workspace-alert" role="alert">{errorMessage}</p>}
      {notice && <p className="workspace-notice" role="status">{notice}</p>}
      <p className="workspace-muted timer-hint">
        Timer berjalan disimpan sementara di frontend; pindah menu tetap mempertahankannya, tetapi refresh halaman mengakhirinya.
      </p>
    </section>
  );
}

export default TimerPanel;
