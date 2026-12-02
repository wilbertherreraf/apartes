import { apiFetch } from './client';

/** Moneda en la que el proveedor cotiza el costo. */
export type PriceCurrency = 'USD' | 'BOB';

/** Espejo de `ImportProfileSummary` (backend). No incluye column_map. */
export interface ImportProfileSummary {
  id: number;
  name: string;
  type: 'EXCEL' | 'PDF_DIGITAL';
  /** Fila Excel donde está la cabecera (PDM la tiene en la 14). */
  headerRow: number;
  priceCurrency: PriceCurrency;
}

/** Espejo de `StagingRowView`. */
export interface StagingRowView {
  rowNumber: number;
  supplierCode: string | null;
  description: string | null;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  /** Monto tal como viene en el archivo, en la moneda del perfil. */
  costOriginal: number | null;
  piecesPerBundle: number | null;
  errorCodes: string[];
}

/** Espejo de `ImportPreview`. */
export interface ImportPreview {
  id: number;
  fileName: string;
  status: 'STAGING' | 'PUBLISHED' | 'REJECTED';
  porcentajeAdicion: number;
  tasaCambioUsdBs: number;
  priceCurrency: PriceCurrency;
  fleteTotal: number;
  aduanaTotal: number;
  polizaTotal: number;
  createdAt: string;
  totalRows: number;
  rowsWithErrors: number;
  rows: StagingRowView[];
}

/** Espejo de `ImportDocumentSummary`. */
export interface ImportDocumentSummary {
  id: number;
  fileName: string;
  status: 'STAGING' | 'PUBLISHED' | 'REJECTED';
  createdAt: string;
  publishedAt: string | null;
}

/** Espejo de `PublishSummary`. */
export interface PublishSummary {
  documentId: number;
  published: number;
  skipped: number;
  productsCreated: number;
  productsUpdated: number;
  pricesChanged: number;
}

export interface CreateImportInput {
  file: File;
  profileId: number;
  porcentajeAdicion: number;
  tasaCambioUsdBs: number;
  fleteTotal: number;
  aduanaTotal: number;
  polizaTotal: number;
}

export function listProfiles(): Promise<ImportProfileSummary[]> {
  return apiFetch<ImportProfileSummary[]>('/api/imports/profiles');
}

export function listImports(): Promise<ImportDocumentSummary[]> {
  return apiFetch<ImportDocumentSummary[]>('/api/imports');
}

export function getImport(id: number): Promise<ImportPreview> {
  return apiFetch<ImportPreview>(`/api/imports/${id}`);
}

export function publishImport(id: number): Promise<PublishSummary> {
  return apiFetch<PublishSummary>(`/api/imports/${id}/publish`, { method: 'POST' });
}

export function createImport(input: CreateImportInput): Promise<ImportPreview> {
  const form = new FormData();
  form.set('file', input.file);
  form.set('profileId', String(input.profileId));
  form.set('porcentajeAdicion', String(input.porcentajeAdicion));
  form.set('tasaCambioUsdBs', String(input.tasaCambioUsdBs));
  form.set('fleteTotal', String(input.fleteTotal));
  form.set('aduanaTotal', String(input.aduanaTotal));
  form.set('polizaTotal', String(input.polizaTotal));
  return apiFetch<ImportPreview>('/api/imports', { method: 'POST', body: form });
}
