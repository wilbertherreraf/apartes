import type {
  Page,
  PaymentInput,
  PaymentResponse,
  PaymentUpdateInput,
} from '@importadora/shared-types';
import { apiFetch } from './client';

/** Alias historico: el DTO del backend ahora incluye `voided`. */
export type PaymentSummary = PaymentResponse;
export type { PaymentInput, PaymentUpdateInput };

export function listPayments(
  voided?: boolean,
  page = 0,
  size = 20,
): Promise<Page<PaymentSummary>> {
  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if (voided !== undefined) {
    params.set('voided', String(voided));
  }
  return apiFetch<Page<PaymentSummary>>(`/api/payments?${params.toString()}`);
}

export function listAdminPayments(
  query = '',
  voided = false,
  page = 0,
  size = 20,
): Promise<Page<PaymentSummary>> {
  const params = new URLSearchParams({
    q: query,
    voided: String(voided),
    page: String(page),
    size: String(size),
  });
  return apiFetch<Page<PaymentSummary>>(`/api/admin/payments?${params.toString()}`);
}

export function createPayment(input: PaymentInput): Promise<PaymentSummary> {
  return apiFetch<PaymentSummary>('/api/admin/payments', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updatePayment(
  id: number,
  input: PaymentUpdateInput,
): Promise<PaymentSummary> {
  return apiFetch<PaymentSummary>(`/api/admin/payments/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}

/** Anulacion logica: no existe DELETE (405). */
export function voidPayment(id: number): Promise<PaymentSummary> {
  return updatePayment(id, { voided: true });
}
