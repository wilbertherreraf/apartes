/** Linea del pedido en curso (memoria; se persiste recien al confirmar). */
export interface CartLine {
  productId: number;
  internalCode: string;
  description: string;
  unitPriceCents: number;
  quantity: number;
}

export function cartTotalCents(lines: CartLine[]): number {
  return lines.reduce((total, line) => total + line.unitPriceCents * line.quantity, 0);
}

export function money(cents: number): string {
  return `Bs ${(cents / 100).toFixed(2)}`;
}
