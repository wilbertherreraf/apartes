import type { MovementType, Page, StockLocation } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `StockSummary` (backend `dto/StockSummary`). */
export interface StockSummary {
  stockId: number;
  productId: number;
  internalCode: string;
  description: string;
  brand: string | null;
  locationType: StockLocation;
  distributorId: number | null;
  distributorName: string | null;
  quantity: number;
  reserved: number;
  available: number;
  minQuantity: number;
  lowStock: boolean;
  daysInStock: number | null;
  /** Solo ADMIN; el DISTRIBUTOR no recibe estas claves. */
  unitCost?: number | null;
  unitPrice?: number | null;
}

/** Espejo de `MovementSummary` (bitacora de stock). */
export interface MovementSummary {
  id: number;
  productId: number;
  internalCode: string;
  locationType: StockLocation;
  distributorName: string | null;
  movementType: MovementType;
  quantity: number;
  referenceId: number | null;
  note: string | null;
  createdAt: string;
}

export interface StockListParams {
  q?: string;
  locationType?: StockLocation | '';
  distributorId?: number;
  lowStock?: boolean;
  page?: number;
  size?: number;
}

export interface StockAdjustmentInput {
  productId: number;
  locationType: StockLocation;
  distributorId?: number | null;
  quantityDelta: number;
  minQuantity?: number | null;
  note?: string | null;
}

export interface ReservationTtl {
  reservationTtlHours: number;
}

export function listStock(params: StockListParams = {}): Promise<Page<StockSummary>> {
  const search = new URLSearchParams({
    q: params.q ?? '',
    lowStock: String(params.lowStock ?? false),
    page: String(params.page ?? 0),
    size: String(params.size ?? 20),
  });
  if (params.locationType !== undefined && params.locationType !== '') {
    search.set('locationType', params.locationType);
  }
  if (params.distributorId !== undefined) {
    search.set('distributorId', String(params.distributorId));
  }
  return apiFetch<Page<StockSummary>>(`/api/stock?${search.toString()}`);
}

export function listStockMovements(
  productId?: number,
  page = 0,
  size = 20,
): Promise<Page<MovementSummary>> {
  const search = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if (productId !== undefined) {
    search.set('productId', String(productId));
  }
  return apiFetch<Page<MovementSummary>>(`/api/stock/movements?${search.toString()}`);
}

export function adjustStock(input: StockAdjustmentInput): Promise<StockSummary> {
  return apiFetch<StockSummary>('/api/stock/adjustments', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function getSettings(): Promise<ReservationTtl> {
  return apiFetch<ReservationTtl>('/api/admin/settings');
}

export function updateReservationTtl(hours: number): Promise<ReservationTtl> {
  return apiFetch<ReservationTtl>('/api/admin/settings/reservation-ttl-hours', {
    method: 'PUT',
    body: JSON.stringify({ hours }),
  });
}
