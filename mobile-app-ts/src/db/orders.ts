import type { OrderType } from '@importadora/shared-types';
import type { CreateOrderPayload } from '../api/orders';
import { getDb } from './database';

export interface NewOrderLine {
  productId: number;
  internalCode: string;
  description: string;
  unitPriceCents: number;
  quantity: number;
}

export interface LocalOrder {
  clientUuid: string;
  type: OrderType;
  status: string;
  totalCents: number;
  createdAt: string;
  itemCount: number;
}

interface OrderRow {
  client_uuid: string;
  type: OrderType;
  status: string;
  total_cents: number;
  created_at: string;
  item_count: number;
}

/**
 * UUID v4 armado en SQLite: el pedido se puede crear sin red.
 * Java valida el formato 8-4-4-4-12, por eso los guiones.
 */
async function newClientUuid(): Promise<string> {
  const db = await getDb();
  const row = await db.getFirstAsync<{ uuid: string }>(
    `SELECT lower(
        hex(randomblob(4)) || '-' ||
        hex(randomblob(2)) || '-4' ||
        substr(hex(randomblob(2)), 2) || '-' ||
        substr('89ab', 1 + (abs(random()) % 4), 1) ||
        substr(hex(randomblob(2)), 2) || '-' ||
        hex(randomblob(6))
     ) AS uuid`,
  );
  if (row === null) {
    throw new Error('No se pudo generar el identificador del pedido');
  }
  return row.uuid;
}

/**
 * Crea el pedido local + su entrada en sync_outbox en la MISMA transaccion.
 * El precio guardado es solo referencia local; al subir, el servidor
 * recalcula con el precio vigente.
 */
export async function createLocalOrder(
  type: OrderType,
  lines: NewOrderLine[],
): Promise<string> {
  if (lines.length === 0) {
    throw new Error('El pedido no tiene productos');
  }
  const db = await getDb();
  const clientUuid = await newClientUuid();
  const createdAt = new Date().toISOString();
  const totalCents = lines.reduce(
    (total, line) => total + line.unitPriceCents * line.quantity,
    0,
  );
  const payload: CreateOrderPayload = {
    clientUuid,
    type,
    lines: lines.map((line) => ({
      productId: line.productId,
      quantity: line.quantity,
    })),
  };

  await db.withTransactionAsync(async () => {
    await db.runAsync(
      'INSERT INTO local_orders (client_uuid, type, status, total_cents, created_at) ' +
        "VALUES (?, ?, 'PENDING_SYNC', ?, ?)",
      [clientUuid, type, totalCents, createdAt],
    );
    const statement = await db.prepareAsync(
      'INSERT INTO local_order_lines ' +
        '(client_uuid, product_id, internal_code, description, quantity, unit_price_cents) ' +
        'VALUES (?, ?, ?, ?, ?, ?)',
    );
    try {
      for (const line of lines) {
        await statement.executeAsync([
          clientUuid,
          line.productId,
          line.internalCode,
          line.description,
          line.quantity,
          line.unitPriceCents,
        ]);
      }
    } finally {
      await statement.finalizeAsync();
    }
    await db.runAsync(
      "INSERT INTO sync_outbox (entity, payload, created_at) VALUES ('order', ?, ?)",
      [JSON.stringify(payload), createdAt],
    );
  });

  return clientUuid;
}

export async function listLocalOrders(limit: number): Promise<LocalOrder[]> {
  const db = await getDb();
  const rows = await db.getAllAsync<OrderRow>(
    `SELECT o.client_uuid, o.type, o.status, o.total_cents, o.created_at,
            (SELECT COUNT(*) FROM local_order_lines l WHERE l.client_uuid = o.client_uuid)
              AS item_count
       FROM local_orders o
      ORDER BY o.created_at DESC
      LIMIT ?`,
    [limit],
  );
  return rows.map((row) => ({
    clientUuid: row.client_uuid,
    type: row.type,
    status: row.status,
    totalCents: row.total_cents,
    createdAt: row.created_at,
    itemCount: row.item_count,
  }));
}

/** El servidor acepto el pedido: deja de ser local-only y toma su estado. */
export async function markOrderSynced(clientUuid: string, status: string): Promise<void> {
  const db = await getDb();
  await db.runAsync(
    'UPDATE local_orders SET status = ?, synced_at = ? WHERE client_uuid = ?',
    [status, new Date().toISOString(), clientUuid],
  );
}

export interface RemoteOrderStatus {
  clientUuid: string;
  status: string;
}

/**
 * Copia el estado que manda el servidor (PENDING/CONFIRMED/CANCELLED/DELIVERED).
 * Nunca toca PENDING_SYNC: el pedido que aun no subio conserva su estado local.
 */
export async function applyRemoteStatuses(rows: RemoteOrderStatus[]): Promise<number> {
  if (rows.length === 0) {
    return 0;
  }
  const db = await getDb();
  const now = new Date().toISOString();
  let updated = 0;
  await db.withTransactionAsync(async () => {
    for (const row of rows) {
      const result = await db.runAsync(
        'UPDATE local_orders SET status = ?, synced_at = coalesce(synced_at, ?) ' +
          "WHERE client_uuid = ? AND status <> 'PENDING_SYNC' AND status <> ?",
        [row.status, now, row.clientUuid, row.status],
      );
      updated += result.changes;
    }
  });
  return updated;
}

export interface OutboxItem {
  id: number;
  entity: string;
  payload: string;
}

export async function pendingOutbox(): Promise<OutboxItem[]> {
  const db = await getDb();
  return db.getAllAsync<OutboxItem>(
    'SELECT id, entity, payload FROM sync_outbox WHERE sent_at IS NULL ORDER BY id',
  );
}

export async function markOutboxSent(id: number): Promise<void> {
  const db = await getDb();
  await db.runAsync('UPDATE sync_outbox SET sent_at = ? WHERE id = ?', [
    new Date().toISOString(),
    id,
  ]);
}

export async function countPendingSync(): Promise<number> {
  const db = await getDb();
  const row = await db.getFirstAsync<{ total: number }>(
    'SELECT COUNT(*) AS total FROM sync_outbox WHERE sent_at IS NULL',
  );
  return row?.total ?? 0;
}
