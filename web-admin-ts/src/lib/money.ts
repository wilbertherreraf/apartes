/** Precios en bolivianos para mostrar. La API envia numeros, no strings. */
export function formatBs(value: number | null): string {
  if (value === null) {
    return '—';
  }
  return new Intl.NumberFormat('es-BO', {
    style: 'currency',
    currency: 'BOB',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(value);
}
