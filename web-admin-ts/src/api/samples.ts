import type { Page, SampleStatus } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `SampleSummary`. */
export interface SampleSummary {
  id: number;
  customerId: number;
  customerName: string | null;
  productId: number;
  internalCode: string | null;
  description: string | null;
  quantity: number;
  status: SampleStatus;
  deliveredAt: string | null;
  returnedAt: string | null;
  createdAt: string;
}

export interface SampleCreateInput {
  customerId: number;
  productId: number;
  quantity: number;
}

export function listSamples(page = 0, size = 20): Promise<Page<SampleSummary>> {
  return apiFetch<Page<SampleSummary>>(`/api/samples?page=${page}&size=${size}`);
}

export function createSample(input: SampleCreateInput): Promise<SampleSummary> {
  return apiFetch<SampleSummary>('/api/samples', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function sellSample(id: number): Promise<SampleSummary> {
  return apiFetch<SampleSummary>(`/api/samples/${id}/sell`, { method: 'POST' });
}

export function returnSample(id: number): Promise<SampleSummary> {
  return apiFetch<SampleSummary>(`/api/samples/${id}/return`, { method: 'POST' });
}
