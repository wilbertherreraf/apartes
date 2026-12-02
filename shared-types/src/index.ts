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

export const RESERVATION_STATUSES = ['PENDING', 'CONFIRMED', 'EXPIRED', 'CANCELLED'] as const;
export type ReservationStatus = (typeof RESERVATION_STATUSES)[number];

export const SAMPLE_STATUSES = ['CONSIGNMENT', 'SOLD', 'RETURNED'] as const;
export type SampleStatus = (typeof SAMPLE_STATUSES)[number];

export const CREDIT_STATUSES = ['PENDING', 'APPROVED', 'REJECTED'] as const;
export type CreditStatus = (typeof CREDIT_STATUSES)[number];

export const STOCK_LOCATIONS = ['MAIN_STORE', 'REGIONAL_DISTRIBUTOR', 'IN_TRANSIT'] as const;
export type StockLocation = (typeof STOCK_LOCATIONS)[number];

export const MOVEMENT_TYPES = ['ENTRY', 'EXIT', 'REENTRY', 'TRANSFER'] as const;
export type MovementType = (typeof MOVEMENT_TYPES)[number];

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

export interface SessionUser {
  id: number;
  email: string;
  role: Role;
}
