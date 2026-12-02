-- V3: perfiles reales de docs/.
--   1. Cabecera configurable por perfil (PDM tiene 13 filas de preambulo).
--   2. Moneda del costo por perfil: los proveedores de docs/ cotizan en Bs.
--   3. supplier_references / staging_products: guardar el monto original y su moneda
--      (antes el nombre cost_original_usd mentia cuando el archivo venia en Bs).
--   4. Cliente demo para probar login y pedidos desde el movil.
--
-- No editar V1/V2: este archivo es la unica via de cambio de esquema.

-- 1 + 2. Configuracion del perfil de importacion.
ALTER TABLE import_profiles
    ADD COLUMN header_row integer NOT NULL DEFAULT 1 CHECK (header_row >= 1),
    ADD COLUMN price_currency text NOT NULL DEFAULT 'USD'
        CHECK (price_currency IN ('USD', 'BOB'));

-- 3. Costo original honesto: monto tal como viene en el archivo + su moneda.
ALTER TABLE supplier_references RENAME COLUMN cost_original_usd TO cost_original;
ALTER TABLE supplier_references
    ADD COLUMN cost_currency text NOT NULL DEFAULT 'USD'
        CHECK (cost_currency IN ('USD', 'BOB'));

ALTER TABLE staging_products RENAME COLUMN cost_original_usd TO cost_original;

-- 3. Perfiles reales (ver docs/). Ambos cotizan en Bs.
--    LISTA GENERAL: la fila 1 esta vacia y la cabecera esta en la 2.
--    No hay codigo de proveedor: la REFERENCIA (B) es el identificador y
--    tambien la referencia OEM.
UPDATE import_profiles
   SET name = 'LISTA GENERAL (BOB)',
       header_row = 2,
       price_currency = 'BOB',
       column_map = '{
         "description": "A",
         "supplierCode": "B",
         "referenceOem": "B",
         "brand": "C",
         "cost": "D",
         "piecesPerBundle": "E"
       }'::jsonb
 WHERE id = 1;

-- PRODUCTOS PDM: filas 1-13 son titulos/notas; cabecera en fila 14.
--    Sin referencia OEM, sin piezas y sin vehiculo.
INSERT INTO import_profiles (name, type, column_map, header_row, price_currency)
VALUES (
    'PRODUCTOS PDM (BOB)',
    'EXCEL',
    '{
      "supplierCode": "A",
      "description": "B",
      "brand": "D",
      "cost": "C"
    }'::jsonb,
    14,
    'BOB'
);

-- 4. Cliente demo. Password: Cambiar123!  ·  PIN: 1234 (placeholder:
--    la validacion de PIN todavia no esta implementada).
INSERT INTO customers (name, phone, informative_credit_limit, pin_hash)
VALUES (
    'Tienda Demo',
    '70000000',
    0,
    '$2a$10$tJx8WQV0HCpIteLtqTUR9.Cj2lBvQnuGZ9vzyBAxSB0leZEbnS59W'
);

INSERT INTO users (email, password_hash, role, active, customer_id)
VALUES (
    'tienda@demo.local',
    '$2a$10$wWfMcNU/QhQAoDeHouHhF.8gzHBgSiJ21k531oVMx522KPR1hgvlK',
    'CUSTOMER',
    true,
    (SELECT id FROM customers WHERE phone = '70000000')
);
