-- V6: campos y constraints para ABMs (spec docs/specs/add-abms-and-roles.md).
-- Solo aditivo/rename; no borra datos. No editar V1-V5.
--
-- Reglas:
--   * customers.owner_name es el nombre del propietario que usa el ABM.
--   * customers.phone NO es unico (puede haber telefonos compartidos).
--   * customers.carnet es unico cuando viene informado.
--   * payments usa anulacion logica (voided); no existe DELETE.

-- 1. customers: rename + carnet + busquedas.
ALTER TABLE customers RENAME COLUMN name TO owner_name;
ALTER TABLE customers ADD COLUMN carnet text;
ALTER TABLE customers ADD CONSTRAINT customers_carnet_uk UNIQUE (carnet);

DROP INDEX customers_phone_uk;
CREATE INDEX customers_phone_idx ON customers (phone) WHERE phone IS NOT NULL;
CREATE INDEX customers_carnet_idx ON customers (carnet) WHERE carnet IS NOT NULL;
CREATE INDEX customers_owner_name_trgm ON customers USING gin (owner_name gin_trgm_ops);

-- 2. payments: anulacion logica (sin borrado fisico).
ALTER TABLE payments ADD COLUMN voided boolean NOT NULL DEFAULT false;
CREATE INDEX payments_voided_idx ON payments (voided, payment_date DESC);

-- 3. Busqueda difusa por nombre en catalogos del ABM.
CREATE INDEX external_suppliers_name_trgm ON external_suppliers USING gin (name gin_trgm_ops);
CREATE INDEX regional_distributors_name_trgm ON regional_distributors USING gin (name gin_trgm_ops);

-- 4. master_products: reference_oem difuso (description ya tiene GIN en V1).
CREATE INDEX master_products_ref_trgm ON master_products USING gin (reference_oem gin_trgm_ops);

-- 5. Soporte de la referencia del import_document PUBLISHED mas reciente.
CREATE INDEX supplier_references_product_idx ON supplier_references (product_id);
CREATE INDEX import_documents_published_idx ON import_documents (status, published_at DESC);
