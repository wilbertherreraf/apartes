import type {
  MasterProductAdminResponse,
  MasterProductInput,
  MasterProductResponse,
  Page,
} from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `ProductSummary` (catalogo de venta). */
export interface ProductSummary {
  id: number;
  internalCode: string;
  description: string;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  salePriceBs: number | null;
}

/**
 * Fila del ABM. Para APPROVER el backend omite las claves de precio: por eso
 * son opcionales, no `null` garantizado.
 */
export type MasterProductRow = MasterProductResponse &
  Partial<
    Pick<MasterProductAdminResponse, 'costOriginalUsd' | 'tasaCambioUsdBs' | 'salePriceBs'>
  >;

export function searchProducts(
  query: string,
  page = 0,
  size = 20,
): Promise<Page<ProductSummary>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  return apiFetch<Page<ProductSummary>>(`/api/products?${params.toString()}`);
}

export function listMasterProducts(
  query = '',
  active?: boolean,
  page = 0,
  size = 20,
): Promise<Page<MasterProductRow>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  if (active !== undefined) {
    params.set('active', String(active));
  }
  return apiFetch<Page<MasterProductRow>>(`/api/admin/master-products?${params.toString()}`);
}

export function createMasterProduct(input: MasterProductInput): Promise<MasterProductAdminResponse> {
  return apiFetch<MasterProductAdminResponse>('/api/admin/master-products', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updateMasterProduct(
  id: number,
  input: MasterProductInput,
): Promise<MasterProductAdminResponse> {
  return apiFetch<MasterProductAdminResponse>(`/api/admin/master-products/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}
