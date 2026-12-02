import type { Page, PaymentMethod } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `PaymentSummary`. */
export interface PaymentSummary {
  id: number;
  customerId: number;
  customerName: string | null;
  orderId: number | null;
  amountBs: number;
  method: PaymentMethod;
  reference: string | null;
  paymentDate: string;
}

export interface PaymentCreateInput {
  customerId: number;
  orderId?: number | null;
  amountBs: number;
  method: PaymentMethod;
  reference?: string | null;
}

export function listPayments(page = 0, size = 20): Promise<Page<PaymentSummary>> {
  return apiFetch<Page<PaymentSummary>>(`/api/payments?page=${page}&size=${size}`);
}

export function createPayment(input: PaymentCreateInput): Promise<PaymentSummary> {
  return apiFetch<PaymentSummary>('/api/payments', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}
