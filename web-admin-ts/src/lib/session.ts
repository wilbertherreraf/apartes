import { ROLES, type Role } from '@importadora/shared-types';
import { readToken } from '../api/client';

/**
 * Rol del usuario logueado, leido del claim `role` del access token.
 * No verifica la firma: cada request la valida el backend. null = sin sesion
 * o token ilegible (se trata como sin permisos).
 */
export function currentRole(): Role | null {
  const token = readToken();
  if (token === null) {
    return null;
  }
  const payload = token.split('.')[1];
  if (payload === undefined) {
    return null;
  }
  try {
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const claims: unknown = JSON.parse(atob(padded));
    if (typeof claims !== 'object' || claims === null || !('role' in claims)) {
      return null;
    }
    const role = (claims as { role: unknown }).role;
    return typeof role === 'string' && (ROLES as readonly string[]).includes(role)
      ? (role as Role)
      : null;
  } catch {
    return null;
  }
}
