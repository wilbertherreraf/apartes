import type { Tokens } from './client';
import { apiFetchPublic, saveSession } from './client';

export async function login(email: string, password: string): Promise<void> {
  const tokens = await apiFetchPublic<Tokens>('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email: email.trim(), password }),
  });
  await saveSession(tokens, email.trim());
}
