import type { ApiProblem } from '@importadora/shared-types';
import * as SecureStore from 'expo-secure-store';
import { API_BASE_URL } from './config';

const ACCESS_KEY = 'repuestos.accessToken';
const REFRESH_KEY = 'repuestos.refreshToken';
const EMAIL_KEY = 'repuestos.email';

export interface Tokens {
  accessToken: string;
  refreshToken: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ApiProblem | undefined;

  constructor(status: number, problem?: ApiProblem) {
    super(problem?.detail ?? problem?.title ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

/** El refresh tambien fallo: hay que volver al login. */
export class SessionExpiredError extends Error {
  constructor() {
    super('La sesion venció. Volvé a ingresar.');
    this.name = 'SessionExpiredError';
  }
}

export async function saveSession(tokens: Tokens, email: string): Promise<void> {
  await SecureStore.setItemAsync(ACCESS_KEY, tokens.accessToken);
  await SecureStore.setItemAsync(REFRESH_KEY, tokens.refreshToken);
  await SecureStore.setItemAsync(EMAIL_KEY, email);
}

export async function loadSession(): Promise<{ tokens: Tokens; email: string } | null> {
  const [accessToken, refreshToken, email] = await Promise.all([
    SecureStore.getItemAsync(ACCESS_KEY),
    SecureStore.getItemAsync(REFRESH_KEY),
    SecureStore.getItemAsync(EMAIL_KEY),
  ]);
  if (accessToken === null || refreshToken === null) {
    return null;
  }
  return { tokens: { accessToken, refreshToken }, email: email ?? '' };
}

export async function clearSession(): Promise<void> {
  await Promise.all([
    SecureStore.deleteItemAsync(ACCESS_KEY),
    SecureStore.deleteItemAsync(REFRESH_KEY),
    SecureStore.deleteItemAsync(EMAIL_KEY),
  ]);
}

async function readAccessToken(): Promise<string | null> {
  return SecureStore.getItemAsync(ACCESS_KEY);
}

async function readRefreshToken(): Promise<string | null> {
  return SecureStore.getItemAsync(REFRESH_KEY);
}

async function parseError(response: Response): Promise<ApiError> {
  const problem = await response
    .json()
    .then((body: ApiProblem) => body)
    .catch(() => undefined);
  return new ApiError(response.status, problem);
}

/** Una sola renovacion en vuelo aunque haya varios requests en paralelo. */
let refreshInFlight: Promise<string | null> | null = null;

async function refreshAccessToken(): Promise<string | null> {
  refreshInFlight ??= (async () => {
    const refreshToken = await readRefreshToken();
    if (refreshToken === null) {
      return null;
    }
    try {
      const response = await fetch(`${API_BASE_URL}/api/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      if (!response.ok) {
        await clearSession();
        return null;
      }
      const tokens = (await response.json()) as Tokens;
      await saveSession(tokens, (await SecureStore.getItemAsync(EMAIL_KEY)) ?? '');
      return tokens.accessToken;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

async function request<T>(
  path: string,
  init: RequestInit,
  token: string | null,
  retryOn401: boolean,
): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json');
  if (init.body !== undefined) {
    headers.set('Content-Type', 'application/json');
  }
  if (token !== null) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, { ...init, headers });
  } catch {
    // Sin red: el llamador decide si encola o avisa. No es un 401.
    throw new ApiError(0, {
      type: 'about:blank',
      title: 'Sin conexión',
      status: 0,
      detail: 'No se pudo llegar al servidor. Se puede seguir trabajando offline.',
    });
  }

  if (response.status === 401 && retryOn401) {
    const renewed = await refreshAccessToken();
    if (renewed === null) {
      throw new SessionExpiredError();
    }
    return request<T>(path, init, renewed, false);
  }

  if (!response.ok) {
    throw await parseError(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/** Request autenticado con renovacion automatica del access token. */
export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = await readAccessToken();
  if (token === null) {
    throw new SessionExpiredError();
  }
  return request<T>(path, init, token, true);
}

/** Endpoints publicos: login y refresh. */
export async function apiFetchPublic<T>(path: string, init: RequestInit = {}): Promise<T> {
  return request<T>(path, init, null, false);
}
