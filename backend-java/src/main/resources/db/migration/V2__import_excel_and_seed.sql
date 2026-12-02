-- ============================================================================
-- V2: soporte de importacion Excel + usuario inicial.
--   1. import_profiles.column_map  -> mapeo columna Excel -> campo (configurable por proveedor)
--   2. staging_products.error_codes -> text[] a jsonb (mapeo simple en JPA)
--   3. seed: proveedor generico, perfil Excel, ADMIN inicial
-- ============================================================================

ALTER TABLE import_profiles
    ADD COLUMN column_map jsonb NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE staging_products ALTER COLUMN error_codes DROP DEFAULT;
ALTER TABLE staging_products
    ALTER COLUMN error_codes TYPE jsonb USING to_jsonb(error_codes);
ALTER TABLE staging_products
    ALTER COLUMN error_codes SET DEFAULT '[]'::jsonb;

INSERT INTO external_suppliers (name, country)
VALUES ('Proveedor genérico', 'Panamá');

INSERT INTO import_profiles (name, type, column_map)
VALUES (
    'Excel proveedor estándar',
    'EXCEL',
    '{
      "supplierCode": "A",
      "description": "B",
      "brand": "C",
      "referenceOem": "D",
      "vehicle": "E",
      "costUsd": "F",
      "piecesPerBundle": "G"
    }'::jsonb
);

-- Password inicial: Cambiar123!  (BCrypt). CAMBIAR en el primer login real.
INSERT INTO users (email, password_hash, role, active)
VALUES (
    'admin@importadora.local',
    '$2a$10$aG9xXpjogvPaUdchRCQ9a.YO1asOSj/.ruv/yWoojNaxFxquUp2Cy',
    'ADMIN',
    true
);
