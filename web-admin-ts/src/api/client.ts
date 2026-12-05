import type { ApiProblem } from '@importadora/shared-types';

/** Vacio en dev: Vite hace proxy de /api -> localhost:8080 (ver vite.config.ts). */
const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '';

const TOKEN_KEY = 'repuestos.token';

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ApiProblem | undefined;

  constructor(status: number, problem?: ApiProblem) {
    super(problem?.title ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

export function setToken(token: string | null): void {
  if (token === null) {
    localStorage.removeItem(TOKEN_KEY);
    return;
  }
  localStorage.setItem(TOKEN_KEY, token);
}

/** Para el guard de rutas: no expone el token. */
export function hasToken(): boolean {
  return localStorage.getItem(TOKEN_KEY) !== null;
}

/** Token vigente (o null). Lo usa la sesion para leer el rol del JWT. */
export function readToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = localStorage.getItem(TOKEN_KEY);
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json');
  // FormData debe dejar que el navegador fije el boundary de multipart.
  if (init.body !== undefined && !(init.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }
  if (token !== null) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(`${BASE_URL}${path}`, { ...init, headers });

  if (!response.ok) {
    // Token vencido o revocado: limpiar para que el guard mande a login.
    if (response.status === 401) {
      setToken(null);
    }
    const problem = await response
      .json()
      .then((body: ApiProblem) => body)
      .catch(() => undefined);
    throw new ApiError(response.status, problem);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/**
 * Descarga binaria autenticada (CSV de reportes). Misma sesion y mismo manejo
 * de error que `apiFetch`, pero devuelve el cuerpo como blob.
 */
export async function apiDownload(
  path: string,
): Promise<{ blob: Blob; filename: string | null }> {
  const token = localStorage.getItem(TOKEN_KEY);
  const headers = new Headers();
  if (token !== null) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(`${BASE_URL}${path}`, { headers });

  if (!response.ok) {
    if (response.status === 401) {
      setToken(null);
    }
    const problem = await response
      .json()
      .then((body: ApiProblem) => body)
      .catch(() => undefined);
    throw new ApiError(response.status, problem);
  }

  return {
    blob: await response.blob(),
    filename: filenameOf(response.headers.get('Content-Disposition')),
  };
}

/** Prefiere `filename*=UTF-8''…`, luego `filename="…"` y por ultimo sin comillas. */
function filenameOf(disposition: string | null): string | null {
  if (disposition === null) {
    return null;
  }
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
  if (encoded?.[1] !== undefined) {
    return decodeURIComponent(encoded[1]);
  }
  const quoted = /filename="([^"]+)"/i.exec(disposition);
  if (quoted?.[1] !== undefined) {
    return quoted[1];
  }
  const bare = /filename=([^;]+)/i.exec(disposition);
  return bare?.[1] === undefined ? null : bare[1].trim();
}
