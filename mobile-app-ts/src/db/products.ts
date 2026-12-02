import type { ProductSummary } from '../api/products';
import { getDb } from './database';

export interface LocalProduct {
  productId: number;
  internalCode: string;
  description: string;
  brand: string | null;
  compatibleVehicle: string | null;
  referenceOem: string | null;
  salePriceCents: number;
}

interface ProductRow {
  product_id: number;
  internal_code: string;
  description: string;
  brand: string | null;
  compatible_vehicle: string | null;
  reference_oem: string | null;
  sale_price_cents: number;
}

function toLocal(row: ProductRow): LocalProduct {
  return {
    productId: row.product_id,
    internalCode: row.internal_code,
    description: row.description,
    brand: row.brand,
    compatibleVehicle: row.compatible_vehicle,
    referenceOem: row.reference_oem,
    salePriceCents: row.sale_price_cents,
  };
}

export function priceToCents(priceBs: number): number {
  return Math.round(priceBs * 100);
}

/**
 * Reemplaza el catalogo local completo dentro de una transaccion:
 * si la sincronizacion falla a mitad, queda el catalogo anterior intacto.
 */
export async function replaceCatalog(products: LocalProduct[]): Promise<void> {
  const db = await getDb();
  const now = new Date().toISOString();
  await db.withTransactionAsync(async () => {
    await db.runAsync('DELETE FROM local_products');
    const statement = await db.prepareAsync(
      'INSERT INTO local_products ' +
        '(product_id, internal_code, description, brand, compatible_vehicle, reference_oem, sale_price_cents, updated_at) ' +
        'VALUES (?, ?, ?, ?, ?, ?, ?, ?)',
    );
    try {
      for (const product of products) {
        await statement.executeAsync([
          product.productId,
          product.internalCode,
          product.description,
          product.brand,
          product.compatibleVehicle,
          product.referenceOem,
          product.salePriceCents,
          now,
        ]);
      }
    } finally {
      await statement.finalizeAsync();
    }
  });
}

/** Busqueda local: descripcion, codigo, marca o referencia OEM. */
export async function searchLocalProducts(
  query: string,
  limit: number,
  offset: number,
): Promise<LocalProduct[]> {
  const db = await getDb();
  const trimmed = query.trim();
  const rows = await db.getAllAsync<ProductRow>(
    `SELECT * FROM local_products
      WHERE ? = ''
         OR lower(description) LIKE lower(?) ESCAPE '\\'
         OR lower(internal_code) LIKE lower(?) ESCAPE '\\'
         OR lower(coalesce(brand, '')) LIKE lower(?) ESCAPE '\\'
         OR lower(coalesce(reference_oem, '')) LIKE lower(?) ESCAPE '\\'
      ORDER BY description
      LIMIT ? OFFSET ?`,
    [trimmed, like(trimmed), like(trimmed), like(trimmed), like(trimmed), limit, offset],
  );
  return rows.map(toLocal);
}

export async function countLocalProducts(query: string): Promise<number> {
  const db = await getDb();
  const trimmed = query.trim();
  const row = await db.getFirstAsync<{ total: number }>(
    `SELECT COUNT(*) AS total FROM local_products
      WHERE ? = ''
         OR lower(description) LIKE lower(?) ESCAPE '\\'
         OR lower(internal_code) LIKE lower(?) ESCAPE '\\'
         OR lower(coalesce(brand, '')) LIKE lower(?) ESCAPE '\\'
         OR lower(coalesce(reference_oem, '')) LIKE lower(?) ESCAPE '\\'`,
    [trimmed, like(trimmed), like(trimmed), like(trimmed), like(trimmed)],
  );
  return row?.total ?? 0;
}

function like(value: string): string {
  return `%${value.replace(/[\\%_]/g, (match) => `\\${match}`)}%`;
}

export function fromApi(product: ProductSummary): LocalProduct {
  return {
    productId: product.id,
    internalCode: product.internalCode,
    description: product.description,
    brand: product.brand,
    compatibleVehicle: product.compatibleVehicle,
    referenceOem: product.referenceOem,
    salePriceCents: priceToCents(product.salePriceBs),
  };
}
