import type {
  ExternalSupplierInput,
  ExternalSupplierResponse,
  Page,
  RegionalDistributorInput,
  RegionalDistributorResponse,
  UserInput,
  UserResponse,
} from '@importadora/shared-types';
import { apiFetch } from './client';

function pageParams(query: string, active: boolean | undefined, page: number, size: number): string {
  const params = new URLSearchParams({
    q: query,
    page: String(page),
    size: String(size),
  });
  if (active !== undefined) {
    params.set('active', String(active));
  }
  return params.toString();
}

// --- Proveedores externos ---------------------------------------------------

export function listSuppliers(
  query = '',
  active?: boolean,
  page = 0,
  size = 20,
): Promise<Page<ExternalSupplierResponse>> {
  return apiFetch<Page<ExternalSupplierResponse>>(
    `/api/admin/external-suppliers?${pageParams(query, active, page, size)}`,
  );
}

export function createSupplier(input: ExternalSupplierInput): Promise<ExternalSupplierResponse> {
  return apiFetch<ExternalSupplierResponse>('/api/admin/external-suppliers', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updateSupplier(
  id: number,
  input: ExternalSupplierInput,
): Promise<ExternalSupplierResponse> {
  return apiFetch<ExternalSupplierResponse>(`/api/admin/external-suppliers/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}

// --- Usuarios ---------------------------------------------------------------

export function listUsers(
  query = '',
  active?: boolean,
  page = 0,
  size = 20,
): Promise<Page<UserResponse>> {
  return apiFetch<Page<UserResponse>>(
    `/api/admin/users?${pageParams(query, active, page, size)}`,
  );
}

export function createUser(input: UserInput): Promise<UserResponse> {
  return apiFetch<UserResponse>('/api/admin/users', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updateUser(id: number, input: UserInput): Promise<UserResponse> {
  return apiFetch<UserResponse>(`/api/admin/users/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}

// --- Distribuidores regionales ---------------------------------------------

export function listRegionalDistributors(
  query = '',
  active?: boolean,
  page = 0,
  size = 20,
): Promise<Page<RegionalDistributorResponse>> {
  return apiFetch<Page<RegionalDistributorResponse>>(
    `/api/admin/regional-distributors?${pageParams(query, active, page, size)}`,
  );
}

export function createRegionalDistributor(
  input: RegionalDistributorInput,
): Promise<RegionalDistributorResponse> {
  return apiFetch<RegionalDistributorResponse>('/api/admin/regional-distributors', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function updateRegionalDistributor(
  id: number,
  input: RegionalDistributorInput,
): Promise<RegionalDistributorResponse> {
  return apiFetch<RegionalDistributorResponse>(`/api/admin/regional-distributors/${id}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  });
}
