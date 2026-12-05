import type {
  CustomerInput,
  CustomerResponse,
  CustomerSummary,
  Page,
} from '@importadora/shared-types';
import type { OrderSummary } from './orders';
import type { PaymentSummary } from './payments';
import type { SampleSummary } from './samples';
import { apiFetch } from './client';

export type { CustomerInput, CustomerResponse, CustomerSummary };

/** Espejo de `CustomerSummaryDetail` (ficha 360, solo ADMIN). */
export interface CustomerSummaryDetail {
  customer: CustomerResponse;
  balanceBs: number;
  creditLimitBs: number;
  creditUsagePct: number | null;
  lastPaymentAt: string | null;
  daysSinceLastPayment: number | null;
  lastOrderAt: string | null;
  orders: OrderSummary[];
  payments: PaymentSummary[];
  samples: SampleSummary[];
  openSamples: number;
}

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

/** Ficha 360 con saldos y últimos movimientos (solo ADMIN). */
export function getCustomerSummary(id: number): Promise<CustomerSummaryDetail> {
  return apiFetch<CustomerSummaryDetail>(`/api/admin/customers/${id}/summary`);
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
