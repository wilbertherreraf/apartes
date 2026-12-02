import type { Page } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `CustomerSummary`. Dinero como number: la API envía números. */
export interface CustomerSummary {
  id: number;
  name: string;
  phone: string | null;
  creditLimitBs: number;
  currentBalanceBs: number;
}

export function searchCustomers(query = '', page = 0, size = 100): Promise<Page<CustomerSummary>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  return apiFetch<Page<CustomerSummary>>(`/api/customers?${params.toString()}`);
}
