export type UserRole = "USER" | "ADMIN";

export interface CurrentUser {
  id: number;
  name: string;
  email: string;
  role: UserRole;
}

export class LoginApiError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "LoginApiError";
  }
}

function readCsrfCookie(): string | null {
  const cookie = document.cookie
    .split("; ")
    .find((part) => part.startsWith("XSRF-TOKEN="));

  return cookie ? decodeURIComponent(cookie.slice("XSRF-TOKEN=".length)) : null;
}

export async function getCsrfToken(): Promise<string> {
  const existingToken = readCsrfCookie();
  if (existingToken) {
    return existingToken;
  }

  const response = await fetch("/api/me", {
    credentials: "include",
    headers: { Accept: "application/json" },
  });

  if (response.status !== 401 && !response.ok) {
    throw new LoginApiError("Sesi keamanan tidak dapat disiapkan. Coba lagi.");
  }

  const token = readCsrfCookie();
  if (!token) {
    throw new LoginApiError("Sesi keamanan tidak tersedia. Muat ulang halaman dan coba lagi.");
  }

  return token;
}

function isCurrentUser(value: unknown): value is CurrentUser {
  if (typeof value !== "object" || value === null) {
    return false;
  }

  const user = value as Record<string, unknown>;
  return (
    typeof user.id === "number" &&
    typeof user.name === "string" &&
    typeof user.email === "string" &&
    (user.role === "USER" || user.role === "ADMIN")
  );
}

export async function getCurrentUser(): Promise<CurrentUser | null> {
  const response = await fetch("/api/me", {
    credentials: "include",
    headers: { Accept: "application/json" },
  });

  if (response.status === 401) {
    return null;
  }
  if (!response.ok) {
    throw new LoginApiError("Sesi tidak dapat diperiksa. Coba lagi.");
  }

  const payload: unknown = await response.json();
  if (!isCurrentUser(payload)) {
    throw new LoginApiError("Respons sesi tidak sesuai. Muat ulang halaman.");
  }

  return payload;
}

export async function login(email: string, password: string): Promise<CurrentUser> {
  const csrfToken = await getCsrfToken();
  const response = await fetch("/api/auth/login", {
    method: "POST",
    credentials: "include",
    headers: {
      Accept: "application/json",
      "Content-Type": "application/json",
      "X-XSRF-TOKEN": csrfToken,
    },
    body: JSON.stringify({ email: email.trim(), password }),
  });

  if (response.status === 401) {
    throw new LoginApiError("Email atau password tidak valid.");
  }
  if (response.status === 400) {
    throw new LoginApiError("Email atau password belum diisi dengan benar.");
  }
  if (!response.ok) {
    throw new LoginApiError("Login tidak dapat diproses saat ini. Coba lagi.");
  }

  const payload: unknown = await response.json();
  if (!isCurrentUser(payload)) {
    throw new LoginApiError("Respons login tidak sesuai. Coba muat ulang halaman.");
  }

  return payload;
}
