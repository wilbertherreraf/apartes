import type { OrderType, Page } from '@importadora/shared-types';
import { apiFetch } from './client';

export interface OrderLinePayload {
  productId: number;
  quantity: number;
}

/** Lo que se guarda en sync_outbox y se envia al reconectar. */
export interface CreateOrderPayload {
  clientUuid: string;
  type: OrderType;
  lines: OrderLinePayload[];
}

/** Espejo de `OrderLineView` (backend). */
export interface OrderLineView {
  productId: number;
  internalCode: string | null;
  description: string | null;
  quantity: number;
  unitPriceBs: number;
  lineTotalBs: number;
}

/** Espejo de `OrderSummary` (backend). */
export interface OrderSummary {
  id: number;
  customerName: string | null;
  distributorId: number | null;
  distributorName: string | null;
  clientUuid: string | null;
  type: OrderType;
  status: string;
  totalBs: number;
  createdAt: string;
  lines: OrderLineView[];
}

/**
 * El servidor pone el precio vigente: el movil no envia precios.
 * Idempotente por clientUuid: reintentar no duplica el pedido.
 */
export function createOrder(payload: CreateOrderPayload): Promise<OrderSummary> {
  return apiFetch<OrderSummary>('/api/orders', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

/** Pedidos ya recibidos por el servidor: el cliente ve el estado actual. */
export function listOrders(page = 0, size = 50): Promise<Page<OrderSummary>> {
  return apiFetch<Page<OrderSummary>>(`/api/orders?page=${page}&size=${size}`);
}
