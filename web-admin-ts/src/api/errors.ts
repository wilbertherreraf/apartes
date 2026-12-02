import { ApiError } from './client';

/** Mensaje legible para un error de la API (ProblemDetail de Spring). */
export function messageOf(error: unknown): string {
  if (error instanceof ApiError) {
    return error.problem?.detail ?? error.problem?.title ?? error.message;
  }
  return error instanceof Error ? error.message : 'Error inesperado';
}
