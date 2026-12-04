import type {
  CustomerInput,
  CustomerResponse,
  CustomerSummary,
  Page,
} from '@importadora/shared-types';
import { apiFetch } from './client';

export type { CustomerInput, CustomerResponse, CustomerSummary };

/** Selector del panel (ADMIN): solo activos, sin datos sensibles. */
export function searchCustomers(
  query = '',
  page = 0,
  size = 100,
): Promise<Page<CustomerSummary>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  return apiFetch<Page<CustomerSummary>>(`/api/customers?${params.toString()}`);
}

/** Listado del ABM: APPROVER recibe el JSON sin saldo ni limite. */
export function listCustomers(
  query = '',
  active?: boolean,
  page = 0,
  size = 20,
): Promise<Page<CustomerResponse>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  if (active !== undefined) {
    params.set('active', String(active));
  }
  return apiFetch<Page<CustomerResponse>>(`/api/admin/customers?${params.toString()}`);
}

export function getCustomer(id: number): Promise<CustomerResponse> {
  return apiFetch<CustomerResponse>(`/api/admin/customers/${id}`);
}

export function createCustomer(input: CustomerInput): Promise<CustomerResponse> {
  return apiFetch<CustomerResponse>('/api/admin/customers', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updateCustomer(id: number, input: CustomerInput): Promise<CustomerResponse> {
  return apiFetch<CustomerResponse>(`/api/admin/customers/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}

/** El CUSTOMER consulta su propio registro. */
export function getMyCustomer(): Promise<CustomerResponse> {
  return apiFetch<CustomerResponse>('/api/customers/me');
}
