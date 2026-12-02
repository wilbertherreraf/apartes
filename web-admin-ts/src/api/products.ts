import type { Page } from '@importadora/shared-types';
import { apiFetch } from './client';

/** Espejo de `ProductSummary`. `salePriceBs` puede faltar si no hay precio vigente. */
export interface ProductSummary {
  id: number;
  internalCode: string;
  description: string;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  salePriceBs: number | null;
}

export function searchProducts(query: string, page = 0, size = 20): Promise<Page<ProductSummary>> {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  return apiFetch<Page<ProductSummary>>(`/api/products?${params.toString()}`);
}
