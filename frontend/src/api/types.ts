export interface Project {
  id: number;
  code: string;
  name: string;
}

export interface Timesheet {
  id: number;
  userId: number;
  userName: string;
  projectId: number;
  projectCode: string;
  projectName: string;
  workDate: string;
  activity: string;
  durationMinutes: number;
  notes: string | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ReportItem {
  userId: number;
  userName: string;
  projectId: number;
  projectCode: string;
  projectName: string;
  entryCount: number;
  totalDurationMinutes: number;
  totalDurationFormatted: string;
}

export interface TimesheetReport {
  totalEntries: number;
  totalDurationMinutes: number;
  totalDurationFormatted: string;
  items: ReportItem[];
}

export interface AppUser {
  id: number;
  name: string;
  email: string;
  role: "USER" | "ADMIN";
  active: boolean;
}
