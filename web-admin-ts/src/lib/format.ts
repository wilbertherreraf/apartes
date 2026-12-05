import type {
  OrderStatus,
  OrderType,
  PaymentMethod,
  SampleStatus,
  StockLocation,
} from '@importadora/shared-types';
import { formatBs } from './money';

/** Dinero en bolivianos; `null` se muestra como guion. */
export function formatMoney(value: number | null): string {
  return formatBs(value);
}

const dateFormat = new Intl.DateTimeFormat('es-BO', { dateStyle: 'short' });
const dateTimeFormat = new Intl.DateTimeFormat('es-BO', {
  dateStyle: 'short',
  timeStyle: 'short',
});

/** Fecha corta en hora local; `null` o invalida se muestra como guion. */
export function formatDate(value: string | null): string {
  if (value === null) {
    return '—';
  }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? '—' : dateFormat.format(parsed);
}

/** Fecha y hora cortas en hora local; `null` o invalida se muestra como guion. */
export function formatDateTime(value: string | null): string {
  if (value === null) {
    return '—';
  }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? '—' : dateTimeFormat.format(parsed);
}

export function paymentMethodLabel(method: PaymentMethod): string {
  switch (method) {
    case 'CASH':
      return 'Efectivo';
    case 'QR':
      return 'QR';
    case 'TRANSFER':
      return 'Transferencia';
  }
}

export function orderTypeLabel(type: OrderType): string {
  switch (type) {
    case 'SALE':
      return 'Venta';
    case 'CREDIT':
      return 'Crédito';
    case 'SAMPLE':
      return 'Muestra';
  }
}

export function orderStatusLabel(status: OrderStatus): string {
  switch (status) {
    case 'PENDING':
      return 'Pendiente';
    case 'CONFIRMED':
      return 'Confirmado';
    case 'DELIVERED':
      return 'Entregado';
    case 'CANCELLED':
      return 'Cancelado';
  }
}

export function sampleStatusLabel(status: SampleStatus): string {
  switch (status) {
    case 'CONSIGNMENT':
      return 'En consignación';
    case 'SOLD':
      return 'Vendida';
    case 'RETURNED':
      return 'Devuelta';
  }
}

export function locationTypeLabel(location: StockLocation): string {
  switch (location) {
    case 'MAIN_STORE':
      return 'Almacén principal';
    case 'REGIONAL_DISTRIBUTOR':
      return 'Distribuidor regional';
    case 'IN_TRANSIT':
      return 'En tránsito';
  }
}
