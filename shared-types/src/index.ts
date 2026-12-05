/**
 * Contratos compartidos backend / web-admin / movil.
 * Fuente de verdad de los valores: backend-java/src/main/resources/db/migration/V1__init.sql
 * Si un CHECK del SQL cambia, actualizar aqui y viceversa.
 */

export const ROLES = ['ADMIN', 'APPROVER', 'DISTRIBUTOR', 'CUSTOMER'] as const;
export type Role = (typeof ROLES)[number];

export const IMPORT_STATUSES = ['STAGING', 'PUBLISHED', 'REJECTED'] as const;
export type ImportStatus = (typeof IMPORT_STATUSES)[number];

export const IMPORT_PROFILE_TYPES = ['EXCEL', 'PDF_DIGITAL'] as const;
export type ImportProfileType = (typeof IMPORT_PROFILE_TYPES)[number];

export const ORDER_TYPES = ['SALE', 'CREDIT', 'SAMPLE'] as const;
export type OrderType = (typeof ORDER_TYPES)[number];

export const ORDER_STATUSES = ['PENDING', 'CONFIRMED', 'DELIVERED', 'CANCELLED'] as const;
export type OrderStatus = (typeof ORDER_STATUSES)[number];

export const RESERVATION_STATUSES = ['PENDING', 'CONFIRMED', 'EXPIRED', 'CANCELLED', 'FULFILLED'] as const;
export type ReservationStatus = (typeof RESERVATION_STATUSES)[number];

export const SAMPLE_STATUSES = ['CONSIGNMENT', 'SOLD', 'RETURNED'] as const;
export type SampleStatus = (typeof SAMPLE_STATUSES)[number];

export const CREDIT_STATUSES = ['PENDING', 'APPROVED', 'REJECTED'] as const;
export type CreditStatus = (typeof CREDIT_STATUSES)[number];

export const STOCK_LOCATION_TYPES = ['MAIN_STORE', 'REGIONAL_DISTRIBUTOR', 'IN_TRANSIT'] as const;
export type StockLocation = (typeof STOCK_LOCATION_TYPES)[number];

export const INVENTORY_MOVEMENT_TYPES = ['ENTRY', 'EXIT', 'REENTRY', 'TRANSFER'] as const;
export type MovementType = (typeof INVENTORY_MOVEMENT_TYPES)[number];

export const PAYMENT_METHODS = ['CASH', 'QR', 'TRANSFER'] as const;
export type PaymentMethod = (typeof PAYMENT_METHODS)[number];

export const CUSTODY_ACTIONS = ['DELIVERY', 'COLLECTION', 'RETURN'] as const;
export type CustodyAction = (typeof CUSTODY_ACTIONS)[number];

/** Respuesta de error de la API (RFC 7807 via spring.mvc.problemdetails). */
export interface ApiProblem {
  type: string;
  title: string;
  status: number;
  detail?: string;
  instance?: string;
}

/** Pagina generica de Spring Data. */
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

// ---------------------------------------------------------------------------
// ABMs (spec docs/specs/add-abms-and-roles.md). Sincronizacion manual con los
// DTOs de backend-java: los campos sensibles son opcionales porque el backend
// los omite del JSON para roles no autorizados.
// ---------------------------------------------------------------------------

export interface CustomerResponse {
  id: number;
  ownerName: string;
  zone: string | null;
  phone: string | null;
  carnet: string | null;
  active: boolean;
  /** Solo ADMIN y el propio CUSTOMER. */
  informativeCreditLimit?: number;
  currentBalance?: number;
}

export interface CustomerSummary {
  id: number;
  ownerName: string;
  phone: string | null;
  creditLimitBs: number;
  currentBalanceBs: number;
}

export interface CustomerInput {
  ownerName: string;
  zone?: string | null;
  phone?: string | null;
  carnet?: string | null;
  informativeCreditLimit?: number;
  /** Obligatorio en alta; opcional en edicion. 4-6 digitos. */
  pin?: string;
  active?: boolean;
}

export interface MasterProductResponse {
  id: number;
  internalCode: string;
  description: string;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  active: boolean;
}

export interface MasterProductAdminResponse extends MasterProductResponse {
  /** Precios del import_document PUBLISHED mas reciente; null si no hay. */
  costOriginalUsd: number | null;
  tasaCambioUsdBs: number | null;
  salePriceBs: number | null;
}

export interface MasterProductInput {
  internalCode: string;
  description: string;
  brand?: string | null;
  compatibleVehicle?: string | null;
  referenceOem?: string | null;
  active?: boolean;
}

export interface PaymentResponse {
  id: number;
  customerId: number;
  customerName: string | null;
  orderId: number | null;
  amountBs: number;
  method: PaymentMethod;
  reference: string | null;
  paymentDate: string;
  voided: boolean;
}

export interface PaymentInput {
  customerId: number;
  orderId?: number | null;
  amountBs: number;
  method: PaymentMethod;
  reference?: string | null;
  paymentDate?: string | null;
}

export interface PaymentUpdateInput {
  orderId?: number | null;
  amountBs?: number;
  method?: PaymentMethod;
  reference?: string | null;
  paymentDate?: string | null;
  voided?: boolean;
}

export interface UserResponse {
  id: number;
  email: string;
  role: Role;
  active: boolean;
  customerId: number | null;
  distributorId: number | null;
}

export interface UserInput {
  email: string;
  role: Role;
  active?: boolean;
  /** Obligatorio en alta; minimo 8 caracteres. */
  password?: string;
  customerId?: number | null;
  distributorId?: number | null;
}

export interface ExternalSupplierResponse {
  id: number;
  name: string;
  country: string | null;
  active: boolean;
}

export interface ExternalSupplierInput {
  name: string;
  country?: string | null;
  active?: boolean;
}

export interface RegionalDistributorResponse {
  id: number;
  name: string;
  zone: string;
  active: boolean;
}

export interface RegionalDistributorInput {
  name: string;
  zone: string;
  active?: boolean;
}

export interface SessionUser {
  id: number;
  email: string;
  role: Role;
}
