import type { CreditStatus, Page } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `OrderLineView`. */
export interface CreditOrderLine {
  productId: number;
  internalCode: string | null;
  description: string | null;
  quantity: number;
  unitPriceBs: number;
  lineTotalBs: number;
}

/** Espejo de `OrderSummary`. */
export interface CreditOrder {
  id: number;
  clientUuid: string | null;
  type: string;
  status: string;
  totalBs: number;
  createdAt: string;
  lines: CreditOrderLine[];
}

/** Espejo de `CreditRequestSummary`. */
export interface CreditRequestSummary {
  id: number;
  status: CreditStatus;
  rejectionReason: string | null;
  approvedBy: number | null;
  approvalDate: string | null;
  createdAt: string;
  customerId: number | null;
  customerName: string | null;
  creditLimitBs: number | null;
  currentBalanceBs: number | null;
  order: CreditOrder | null;
}

export function listCreditRequests(
  status: CreditStatus | '',
  page = 0,
  size = 20,
): Promise<Page<CreditRequestSummary>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status !== '') {
    params.set('status', status);
  }
  return apiFetch<Page<CreditRequestSummary>>(`/api/credit-requests?${params.toString()}`);
}

export function approveCreditRequest(id: number): Promise<CreditRequestSummary> {
  return apiFetch<CreditRequestSummary>(`/api/credit-requests/${id}/approve`, { method: 'POST' });
}

export function rejectCreditRequest(id: number, reason: string): Promise<CreditRequestSummary> {
  return apiFetch<CreditRequestSummary>(`/api/credit-requests/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}
