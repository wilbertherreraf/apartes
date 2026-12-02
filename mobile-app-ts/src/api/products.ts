import type { Page } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `ProductSummary` (backend). */
export interface ProductSummary {
  id: number;
  internalCode: string;
  description: string;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  salePriceBs: number;
}

export function fetchProducts(page: number, size: number): Promise<Page<ProductSummary>> {
  return apiFetch<Page<ProductSummary>>(
    `/api/products?q=&page=${page}&size=${size}`,
  );
}
