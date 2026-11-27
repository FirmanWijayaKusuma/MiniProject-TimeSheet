export interface DateRange {
  dateFrom: string;
  dateTo: string;
}

export function toLocalDateString(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

export function startOfWeek(date: Date): Date {
  const start = new Date(date.getFullYear(), date.getMonth(), date.getDate());
  const daysSinceMonday = (start.getDay() + 6) % 7;
  start.setDate(start.getDate() - daysSinceMonday);
  return start;
}

export function getWeekRange(date: Date): DateRange {
  const start = startOfWeek(date);
  const end = new Date(start);
  end.setDate(end.getDate() + 6);
  return {
    dateFrom: toLocalDateString(start),
    dateTo: toLocalDateString(end),
  };
}

export function shiftWeek(date: Date, amount: number): Date {
  const shifted = startOfWeek(date);
  shifted.setDate(shifted.getDate() + amount * 7);
  return shifted;
}

export function formatDayLabel(dateValue: string): string {
  const [year, month, day] = dateValue.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("id-ID", {
    weekday: "short",
    day: "numeric",
    month: "short",
  });
}
