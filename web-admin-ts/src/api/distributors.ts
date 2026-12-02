import { apiFetch } from './client';

/** Espejo de `DistributorSummary` (backend). */
export interface DistributorSummary {
  id: number;
  name: string;
  zone: string;
}

/** Distribuidores activos; solo ADMIN (alimenta el selector de asignación). */
export function listDistributors(): Promise<DistributorSummary[]> {
  return apiFetch<DistributorSummary[]>('/api/distributors');
}
