import { apiFetch, setToken } from './client';

const REFRESH_KEY = 'repuestos.refresh';

interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
}

export async function login(email: string, password: string): Promise<void> {
  const tokens = await apiFetch<TokenResponse>('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  });
  setToken(tokens.accessToken);
  localStorage.setItem(REFRESH_KEY, tokens.refreshToken);
}

export async function logout(): Promise<void> {
  const refreshToken = localStorage.getItem(REFRESH_KEY);
  // Limpiar local primero: el panel queda usable aunque el backend no responda.
  setToken(null);
  localStorage.removeItem(REFRESH_KEY);
  if (refreshToken === null) {
    return;
  }
  try {
    await apiFetch<void>('/api/auth/logout', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    });
  } catch {
    // El token local ya fue descartado; no hay nada mas que hacer.
  }
}
