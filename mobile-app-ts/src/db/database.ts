import * as SQLite from 'expo-sqlite';

/**
 * Inventario LOCAL del cliente. NO se sincroniza al backend: el importador
 * nunca ve el stock de la tienda (AGENTS.md §2). Solo pedidos, cobros y
 * muestras viajan al servidor (via sync_outbox).
 *
 * Dinero: SQLite no tiene numeric decimal -> se guarda en centavos (INTEGER).
 */
const DB_NAME = 'inventario_local.db';

const SCHEMA = `
PRAGMA journal_mode = WAL;

CREATE TABLE IF NOT EXISTS meta (
  key   TEXT PRIMARY KEY NOT NULL,
  value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS local_products (
  product_id         INTEGER PRIMARY KEY NOT NULL,
  internal_code      TEXT NOT NULL,
  description        TEXT NOT NULL,
  brand              TEXT,
  compatible_vehicle TEXT,
  reference_oem      TEXT,
  sale_price_cents   INTEGER NOT NULL CHECK (sale_price_cents >= 0),
  updated_at         TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS local_products_code_idx ON local_products (internal_code);
CREATE INDEX IF NOT EXISTS local_products_ref_idx  ON local_products (reference_oem);

CREATE TABLE IF NOT EXISTS local_inventory (
  product_id INTEGER PRIMARY KEY NOT NULL,
  quantity   INTEGER NOT NULL DEFAULT 0 CHECK (quantity >= 0),
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS local_sales (
  id             INTEGER PRIMARY KEY AUTOINCREMENT,
  product_id     INTEGER NOT NULL,
  quantity       INTEGER NOT NULL CHECK (quantity > 0),
  unit_price_cents INTEGER NOT NULL CHECK (unit_price_cents >= 0),
  -- Control interno del cliente. NO emite factura ni va al SIAT (AGENTS.md §4).
  es_fiscal_siat INTEGER NOT NULL DEFAULT 0 CHECK (es_fiscal_siat IN (0, 1)),
  created_at     TEXT NOT NULL
);

-- Pedidos creados en el telefono. client_uuid los hace idempotentes al subir.
CREATE TABLE IF NOT EXISTS local_orders (
  client_uuid TEXT PRIMARY KEY NOT NULL,
  type        TEXT NOT NULL DEFAULT 'SALE'
              CHECK (type IN ('SALE', 'CREDIT', 'SAMPLE')),
  status      TEXT NOT NULL DEFAULT 'PENDING_SYNC'
              CHECK (status IN ('PENDING_SYNC', 'PENDING', 'CONFIRMED', 'DELIVERED', 'CANCELLED')),
  total_cents INTEGER NOT NULL DEFAULT 0 CHECK (total_cents >= 0),
  created_at  TEXT NOT NULL,
  synced_at   TEXT
);

CREATE TABLE IF NOT EXISTS local_order_lines (
  id               INTEGER PRIMARY KEY AUTOINCREMENT,
  client_uuid      TEXT NOT NULL,
  product_id       INTEGER NOT NULL,
  internal_code    TEXT NOT NULL,
  description      TEXT NOT NULL,
  quantity         INTEGER NOT NULL CHECK (quantity > 0),
  unit_price_cents INTEGER NOT NULL CHECK (unit_price_cents >= 0)
);
CREATE INDEX IF NOT EXISTS local_order_lines_order_idx ON local_order_lines (client_uuid);

-- Cola de sincronizacion delta: payload JSON ligero, se marca sent_at al confirmar.
CREATE TABLE IF NOT EXISTS sync_outbox (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  entity     TEXT NOT NULL,
  payload    TEXT NOT NULL,
  created_at TEXT NOT NULL,
  sent_at    TEXT
);
CREATE INDEX IF NOT EXISTS sync_outbox_pending_idx ON sync_outbox (sent_at);
`;

let dbPromise: Promise<SQLite.SQLiteDatabase> | null = null;

export function getDb(): Promise<SQLite.SQLiteDatabase> {
  dbPromise ??= SQLite.openDatabaseAsync(DB_NAME);
  return dbPromise;
}

export async function migrateLocal(): Promise<void> {
  const db = await getDb();
  await db.execAsync(SCHEMA);
}

export interface LocalCounts {
  products: number;
  pendingSync: number;
  localOrders: number;
}

export async function readCounts(): Promise<LocalCounts> {
  const db = await getDb();
  const products = await db.getFirstAsync<{ total: number }>(
    'SELECT COUNT(*) AS total FROM local_products',
  );
  const pending = await db.getFirstAsync<{ total: number }>(
    'SELECT COUNT(*) AS total FROM sync_outbox WHERE sent_at IS NULL',
  );
  const orders = await db.getFirstAsync<{ total: number }>(
    'SELECT COUNT(*) AS total FROM local_orders',
  );
  return {
    products: products?.total ?? 0,
    pendingSync: pending?.total ?? 0,
    localOrders: orders?.total ?? 0,
  };
}

/** Ultima sincronizacion de catalogo, en ISO. null si nunca se sincronizo. */
export async function readLastCatalogSync(): Promise<string | null> {
  const db = await getDb();
  const row = await db.getFirstAsync<{ value: string }>(
    "SELECT value FROM meta WHERE key = 'catalog_synced_at'",
  );
  return row?.value ?? null;
}

export async function writeLastCatalogSync(iso: string): Promise<void> {
  const db = await getDb();
  await db.runAsync(
    "INSERT INTO meta (key, value) VALUES ('catalog_synced_at', ?) " +
      'ON CONFLICT(key) DO UPDATE SET value = excluded.value',
    [iso],
  );
}
