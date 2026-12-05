import type { ImportStatus, SampleStatus, StockLocation } from '@importadora/shared-types';
import { apiDownload, apiFetch } from './client';

/** Espejo de `DashboardSummary` (cockpit del ADMIN). */
export interface DashboardSummary {
  pendingOrdersByType: Record<string, number>;
  pendingCredits: AmountCount;
  paymentsToday: AmountCount;
  deliveredToday: AmountCount;
  receivablesTotalBs: number;
  lowStockCount: number;
  staleSamples: QuantityCount;
  stagingImports: number;
}

export interface AmountCount {
  count: number;
  amountBs: number;
}

export interface QuantityCount {
  count: number;
  quantity: number;
}

/** Espejo de `SalesReport`. */
export interface SalesReport {
  totals: {
    amountBs: number;
    units: number;
    orders: number;
    averageTicketBs: number;
    returnsAmountBs: number;
    returnsCount: number;
    netAmountBs: number;
  };
  rows: { period: string; amountBs: number; units: number; orders: number }[];
  topProducts: {
    productId: number;
    internalCode: string;
    description: string;
    units: number;
    amountBs: number;
  }[];
  topCustomers: {
    customerId: number;
    ownerName: string;
    zone: string | null;
    amountBs: number;
  }[];
  byZone: { zone: string | null; amountBs: number; orders: number }[];
}

/** Espejo de `ReceivablesReport`. */
export interface ReceivablesReport {
  totals: { balanceBs: number; overLimitCount: number };
  rows: {
    customerId: number;
    ownerName: string;
    phone: string | null;
    zone: string | null;
    balanceBs: number;
    creditLimitBs: number;
    usagePct: number | null;
    lastPaymentAt: string | null;
    daysSinceLastPayment: number | null;
  }[];
}

/** Espejo de `StockReport`. */
export interface StockReport {
  totals: {
    quantity: number;
    reserved: number;
    available: number;
    valueCostBs: number;
    valueSaleBs: number;
    lowStockCount: number;
  };
  rows: {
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
    unitCost: number | null;
    unitPrice: number | null;
    sold30: number;
    sold90: number;
  }[];
  aging: { bucket: string; products: number; quantity: number }[];
}

/** Espejo de `SamplesReport`. */
export interface SamplesReport {
  totals: {
    consignedQty: number;
    consignedCount: number;
    soldQty: number;
    soldCount: number;
    returnedQty: number;
    returnedCount: number;
    conversionPct: number;
    consignedValueBs: number;
  };
  rows: {
    customerId: number;
    ownerName: string;
    productId: number;
    internalCode: string;
    quantity: number;
    status: SampleStatus;
    deliveredAt: string;
    ageDays: number | null;
  }[];
  byCustomer: {
    customerId: number;
    ownerName: string;
    consignedQty: number;
    soldQty: number;
    returnedQty: number;
  }[];
}

/** Espejo de `ImportsReport`. */
export interface ImportsReport {
  rows: {
    documentId: number;
    fileName: string;
    profileName: string;
    status: ImportStatus;
    publishedAt: string | null;
    rowsTotal: number;
    rowsPublished: number;
    rowsSkipped: number;
  }[];
  errorCounts: { code: string; count: number }[];
  priceChanges: { count: number; increased: number; decreased: number };
  lastPublished: ImportsReport['rows'][number] | null;
}

/** Espejo de `CustomersReport`. */
export interface CustomersReport {
  totals: {
    active: number;
    inactive: number;
    newInRange: number;
    withoutPurchase60: number;
  };
  rows: {
    customerId: number;
    ownerName: string;
    zone: string | null;
    active: boolean;
    lastOrderAt: string | null;
    ordersCount: number;
    amountBs: number;
    balanceBs: number;
  }[];
}

export type ReportParams = Record<string, string | number | boolean | undefined>;

function queryString(params: ReportParams): string {
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== '') {
      search.set(key, String(value));
    }
  });
  const query = search.toString();
  return query === '' ? '' : `?${query}`;
}

export function getReport<T>(path: string, params: ReportParams = {}): Promise<T> {
  return apiFetch<T>(`${path}${queryString(params)}`);
}

/**
 * Descarga autenticada del CSV del reporte y dispara la descarga del navegador.
 * Devuelve el nombre usado (cabecera `Content-Disposition` o el fallback).
 */
export async function downloadReportCsv(
  path: string,
  params: ReportParams,
  fallbackName: string,
): Promise<string> {
  const { blob, filename } = await apiDownload(
    `${path}${queryString({ ...params, format: 'csv' })}`,
  );
  const name = filename ?? fallbackName;
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = name;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
  return name;
}
