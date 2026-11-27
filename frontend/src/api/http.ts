import { getCsrfToken } from "./auth";

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

async function getErrorMessage(response: Response): Promise<string> {
  try {
    const body: unknown = await response.json();
    if (
      typeof body === "object" &&
      body !== null &&
      "message" in body &&
      typeof body.message === "string"
    ) {
      return body.message;
    }
  } catch {
    // Use the status-based message below when the response has no JSON body.
  }

  if (response.status === 401) {
    return "Sesi berakhir. Silakan masuk kembali.";
  }
  if (response.status === 403) {
    return "Akses ditolak.";
  }
  return `Permintaan gagal (${response.status}).`;
}

export async function apiRequest(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  const method = (init.method ?? "GET").toUpperCase();
  headers.set("Accept", "application/json");

  if (!["GET", "HEAD", "OPTIONS"].includes(method)) {
    headers.set("X-XSRF-TOKEN", await getCsrfToken());
  }

  if (init.body && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  let response: Response;
  try {
    response = await fetch(path, {
      ...init,
      headers,
      credentials: "include",
    });
  } catch {
    throw new ApiError("Server tidak dapat dijangkau. Coba lagi.", 0);
  }

  if (!response.ok) {
    throw new ApiError(await getErrorMessage(response), response.status);
  }
  return response;
}

export async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const response = await apiRequest(path, { signal });
  try {
    const payload: unknown = await response.json();
    return payload as T;
  } catch {
    throw new ApiError("Respons server tidak dapat dibaca.", response.status);
  }
}

export async function sendJson<T>(
  path: string,
  method: "POST" | "PUT" | "PATCH",
  body: unknown,
): Promise<T> {
  const response = await apiRequest(path, {
    method,
    body: JSON.stringify(body),
  });
  try {
    const payload: unknown = await response.json();
    return payload as T;
  } catch {
    throw new ApiError("Respons server tidak dapat dibaca.", response.status);
  }
}

export async function deleteResource(path: string): Promise<void> {
  await apiRequest(path, { method: "DELETE" });
}
