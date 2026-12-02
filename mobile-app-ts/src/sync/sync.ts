import { createOrder, listOrders, type CreateOrderPayload } from '../api/orders';
import { fetchProducts } from '../api/products';
import { writeLastCatalogSync } from '../db/database';
import {
  applyRemoteStatuses,
  markOrderSynced,
  markOutboxSent,
  pendingOutbox,
  type RemoteOrderStatus,
} from '../db/orders';
import { fromApi, replaceCatalog, type LocalProduct } from '../db/products';

/** Baja el catalogo completo en paginas de 100 y reemplaza el SQLite local. */
export async function syncCatalog(
  onProgress?: (loaded: number, total: number) => void,
): Promise<number> {
  const all: LocalProduct[] = [];
  let page = 0;
  let totalPages = 1;
  let totalElements = 0;

  while (page < totalPages) {
    const data = await fetchProducts(page, 100);
    totalPages = data.totalPages;
    totalElements = data.totalElements;
    all.push(...data.content.map(fromApi));
    onProgress?.(all.length, totalElements);
    if (data.content.length === 0) {
      break;
    }
    page += 1;
  }

  await replaceCatalog(all);
  await writeLastCatalogSync(new Date().toISOString());
  return all.length;
}

export interface FlushResult {
  sent: number;
  pending: number;
  error: string | null;
}

/**
 * Sube la cola de pedidos. Si falla uno (sin red), corta: reintentar despues.
 * Como el POST es idempotente por client_uuid, reintentar es seguro.
 */
export async function flushOutbox(): Promise<FlushResult> {
  const items = await pendingOutbox();
  let sent = 0;
  let error: string | null = null;

  for (const item of items) {
    try {
      if (item.entity !== 'order') {
        await markOutboxSent(item.id);
        continue;
      }
      const payload = JSON.parse(item.payload) as CreateOrderPayload;
      const created = await createOrder(payload);
      await markOrderSynced(payload.clientUuid, created.status);
      await markOutboxSent(item.id);
      sent += 1;
    } catch (err) {
      error = err instanceof Error ? err.message : String(err);
      break;
    }
  }

  return { sent, pending: items.length - sent, error };
}

/**
 * Baja el estado de los pedidos ya enviados (por ejemplo, un credito aprobado)
 * y actualiza el SQLite local. Sin red lanza: el llamador lo ignora.
 */
export async function refreshOrderStatuses(): Promise<number> {
  const data = await listOrders(0, 100);
  const rows: RemoteOrderStatus[] = [];
  for (const order of data.content) {
    if (order.clientUuid !== null) {
      rows.push({ clientUuid: order.clientUuid, status: order.status });
    }
  }
  return applyRemoteStatuses(rows);
}
