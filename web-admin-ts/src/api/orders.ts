import type { OrderStatus, OrderType, Page } from '@importadora/shared-types';
import { apiFetch } from './client';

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
  status: OrderStatus;
  totalBs: number;
  createdAt: string;
  lines: OrderLineView[];
}

/**
 * ADMIN ve todos los pedidos; el cliente solo los suyos y el DISTRIBUTOR los
 * que tenga asignados (AGENTS.md §0.2).
 */
export function listOrders(page = 0, size = 20): Promise<Page<OrderSummary>> {
  return apiFetch<Page<OrderSummary>>(`/api/orders?page=${page}&size=${size}`);
}

/**
 * Confirmación manual de ventas y muestras (solo ADMIN). El pedido a crédito
 * se decide en Créditos (`/api/credit-requests`), no por aquí.
 */
export function confirmOrder(id: number): Promise<OrderSummary> {
  return apiFetch<OrderSummary>(`/api/orders/${id}/confirm`, { method: 'POST' });
}

/** Asignación manual del reparto a un distribuidor regional (solo ADMIN). */
export function assignOrderDistributor(id: number, distributorId: number): Promise<OrderSummary> {
  return apiFetch<OrderSummary>(`/api/orders/${id}/distributor`, {
    method: 'POST',
    body: JSON.stringify({ distributorId }),
  });
}

/**
 * Entrega al cliente con el PIN que dicta la tienda (ADMIN o el DISTRIBUTOR
 * asignado). El backend verifica el PIN y registra la custodia.
 */
export function deliverOrder(id: number, pin: string): Promise<OrderSummary> {
  return apiFetch<OrderSummary>(`/api/orders/${id}/deliver`, {
    method: 'POST',
    body: JSON.stringify({ pin }),
  });
}

/**
 * Devolución de un pedido entregado: el cliente devuelve la mercadería y
 * confirma con su PIN. El pedido queda CANCELLED.
 */
export function returnOrder(id: number, pin: string): Promise<OrderSummary> {
  return apiFetch<OrderSummary>(`/api/orders/${id}/return`, {
    method: 'POST',
    body: JSON.stringify({ pin }),
  });
}
