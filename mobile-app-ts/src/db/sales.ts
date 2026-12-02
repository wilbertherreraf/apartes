import { getDb } from './database';

/** Linea de venta propia de la tienda (no viaja al backend). */
export interface NewSaleLine {
  productId: number;
  quantity: number;
  unitPriceCents: number;
}

export interface LocalSale {
  id: number;
  productId: number;
  internalCode: string | null;
  description: string | null;
  quantity: number;
  unitPriceCents: number;
  esFiscalSiat: boolean;
  createdAt: string;
}

interface SaleRow {
  id: number;
  product_id: number;
  internal_code: string | null;
  description: string | null;
  quantity: number;
  unit_price_cents: number;
  es_fiscal_siat: number;
  created_at: string;
}

function toLocal(row: SaleRow): LocalSale {
  return {
    id: row.id,
    productId: row.product_id,
    internalCode: row.internal_code,
    description: row.description,
    quantity: row.quantity,
    unitPriceCents: row.unit_price_cents,
    esFiscalSiat: row.es_fiscal_siat === 1,
    createdAt: row.created_at,
  };
}

/**
 * Venta propia de la tienda. Solo control interno: NO emite factura ni va al
 * SIAT (AGENTS.md §4). Se guarda por linea en local_sales.
 */
export async function registerLocalSale(
  lines: NewSaleLine[],
  esFiscalSiat: boolean,
): Promise<void> {
  if (lines.length === 0) {
    throw new Error('La venta no tiene productos');
  }
  const db = await getDb();
  const createdAt = new Date().toISOString();
  await db.withTransactionAsync(async () => {
    const statement = await db.prepareAsync(
      'INSERT INTO local_sales ' +
        '(product_id, quantity, unit_price_cents, es_fiscal_siat, created_at) ' +
        'VALUES (?, ?, ?, ?, ?)',
    );
    try {
      for (const line of lines) {
        await statement.executeAsync([
          line.productId,
          line.quantity,
          line.unitPriceCents,
          esFiscalSiat ? 1 : 0,
          createdAt,
        ]);
      }
    } finally {
      await statement.finalizeAsync();
    }
  });
}

export async function listLocalSales(limit: number): Promise<LocalSale[]> {
  const db = await getDb();
  const rows = await db.getAllAsync<SaleRow>(
    `SELECT s.id, s.product_id, p.internal_code, p.description,
            s.quantity, s.unit_price_cents, s.es_fiscal_siat, s.created_at
       FROM local_sales s
       LEFT JOIN local_products p ON p.product_id = s.product_id
      ORDER BY s.id DESC
      LIMIT ?`,
    [limit],
  );
  return rows.map(toLocal);
}

/** Historial completo para exportar (el panel del cliente es local). */
export async function allLocalSales(): Promise<LocalSale[]> {
  const db = await getDb();
  const rows = await db.getAllAsync<SaleRow>(
    `SELECT s.id, s.product_id, p.internal_code, p.description,
            s.quantity, s.unit_price_cents, s.es_fiscal_siat, s.created_at
       FROM local_sales s
       LEFT JOIN local_products p ON p.product_id = s.product_id
      ORDER BY s.id`,
  );
  return rows.map(toLocal);
}

export async function countLocalSales(): Promise<number> {
  const db = await getDb();
  const row = await db.getFirstAsync<{ total: number }>(
    'SELECT COUNT(*) AS total FROM local_sales',
  );
  return row?.total ?? 0;
}
