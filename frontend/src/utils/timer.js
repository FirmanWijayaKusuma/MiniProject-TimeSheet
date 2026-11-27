export function calculateRoundedMinutes(startedAtMs, stoppedAtMs) {
  if (!Number.isFinite(startedAtMs) || !Number.isFinite(stoppedAtMs) || stoppedAtMs < startedAtMs) {
    throw new RangeError("Timer timestamps must be finite and ordered.");
  }
  return Math.max(1, Math.round((stoppedAtMs - startedAtMs) / 60000));
}

export function formatElapsedTime(milliseconds) {
  const totalSeconds = Math.floor(Math.max(0, milliseconds) / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  return [hours, minutes, seconds]
    .map((value) => String(value).padStart(2, "0"))
    .join(":");
}
