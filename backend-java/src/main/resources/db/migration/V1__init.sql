-- ============================================================================
-- V1: esquema inicial. Alineado a AGENTS.md §4/§6.
-- Reglas clave:
--   * sale_price_bs = cost_original_usd * tasa_cambio_usd_bs * (1 + porcentaje_adicion/100)
--     (se calcula en el service y se persiste; aqui solo se almacena).
--   * flete_total / aduana_total / poliza_total son informativos: NUNCA suman al precio.
--   * Prevalencia: un solo supplier_references.is_current por producto.
--   * Enums como text + CHECK para poder evolucionar sin ALTER TYPE.
-- ============================================================================
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE FUNCTION set_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END $$;

-- ── Clientes y distribuidores ───────────────────────────────────────────────
CREATE TABLE customers (
    id                       bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                     text NOT NULL,
    phone                    text,
    -- Limite informativo: el credito real se aprueba a mano (credit_requests).
    informative_credit_limit numeric(14,2) NOT NULL DEFAULT 0 CHECK (informative_credit_limit >= 0),
    current_balance          numeric(14,2) NOT NULL DEFAULT 0,
    pin_hash                 text NOT NULL,
    active                   boolean NOT NULL DEFAULT true,
    created_at               timestamptz NOT NULL DEFAULT now(),
    updated_at               timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX customers_phone_uk ON customers (phone) WHERE phone IS NOT NULL;

CREATE TABLE regional_distributors (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       text NOT NULL,
    zone       text NOT NULL,
    active     boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- ── Seguridad ───────────────────────────────────────────────────────────────
CREATE TABLE users (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email          text NOT NULL,
    password_hash  text NOT NULL,
    role           text NOT NULL CHECK (role IN ('ADMIN','APPROVER','DISTRIBUTOR','CUSTOMER')),
    active         boolean NOT NULL DEFAULT true,
    customer_id    bigint REFERENCES customers(id),
    distributor_id bigint REFERENCES regional_distributors(id),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT users_role_target_chk CHECK (
        (role = 'CUSTOMER'    AND customer_id IS NOT NULL AND distributor_id IS NULL) OR
        (role = 'DISTRIBUTOR' AND distributor_id IS NOT NULL AND customer_id IS NULL) OR
        (role IN ('ADMIN','APPROVER') AND customer_id IS NULL AND distributor_id IS NULL))
);
CREATE UNIQUE INDEX users_email_uk ON users (lower(email));

CREATE TABLE refresh_tokens (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash text NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    revoked    boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id) WHERE NOT revoked;

-- ── Catalogo maestro ────────────────────────────────────────────────────────
CREATE TABLE master_products (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    internal_code      text NOT NULL,
    description        text NOT NULL,
    brand              text,
    compatible_vehicle text,
    reference_oem      text,
    active             boolean NOT NULL DEFAULT true,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX master_products_code_uk ON master_products (internal_code);
-- Clave de prevalencia (§4): misma referencia + marca => mismo producto.
CREATE UNIQUE INDEX master_products_ref_uk
    ON master_products (lower(brand), lower(reference_oem))
    WHERE reference_oem IS NOT NULL;
CREATE INDEX master_products_ref_idx   ON master_products (reference_oem);
CREATE INDEX master_products_brand_idx ON master_products (brand, compatible_vehicle);
CREATE INDEX master_products_desc_trgm ON master_products USING gin (description gin_trgm_ops);

-- ── Importacion ─────────────────────────────────────────────────────────────
CREATE TABLE external_suppliers (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       text NOT NULL,
    country    text,
    active     boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE import_profiles (
    id     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name   text NOT NULL,
    type   text NOT NULL CHECK (type IN ('EXCEL','PDF_DIGITAL')),
    active boolean NOT NULL DEFAULT true
);

CREATE TABLE import_documents (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id        bigint NOT NULL REFERENCES external_suppliers(id),
    profile_id         bigint NOT NULL REFERENCES import_profiles(id),
    file_name          text NOT NULL,
    file_sha256        text,
    porcentaje_adicion numeric(6,3)  NOT NULL DEFAULT 0 CHECK (porcentaje_adicion >= 0),
    tasa_cambio_usd_bs numeric(12,6) NOT NULL CHECK (tasa_cambio_usd_bs > 0),
    flete_total        numeric(14,2) NOT NULL DEFAULT 0 CHECK (flete_total  >= 0),
    aduana_total       numeric(14,2) NOT NULL DEFAULT 0 CHECK (aduana_total >= 0),
    poliza_total       numeric(14,2) NOT NULL DEFAULT 0 CHECK (poliza_total >= 0),
    status             text NOT NULL DEFAULT 'STAGING'
                       CHECK (status IN ('STAGING','PUBLISHED','REJECTED')),
    uploaded_by        bigint REFERENCES users(id),
    published_at       timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT import_documents_published_chk
        CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL)
);

-- Filas crudas del parseo. Vive solo mientras el documento esta en STAGING.
CREATE TABLE staging_products (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id        bigint NOT NULL REFERENCES import_documents(id) ON DELETE CASCADE,
    row_number         int NOT NULL,
    raw                jsonb NOT NULL,
    supplier_code      text,
    description        text,
    brand              text,
    compatible_vehicle text,
    reference_oem      text,
    cost_original_usd  numeric(14,4) CHECK (cost_original_usd >= 0),
    pieces_per_bundle  int CHECK (pieces_per_bundle > 0),
    -- Errores de vista previa: codigo vacio, precio nulo, fila mal parseada.
    error_codes        text[] NOT NULL DEFAULT '{}',
    created_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT staging_products_row_uk UNIQUE (document_id, row_number)
);

CREATE TABLE supplier_references (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id       bigint NOT NULL REFERENCES import_documents(id),
    product_id        bigint NOT NULL REFERENCES master_products(id),
    supplier_code     text NOT NULL,
    cost_original_usd numeric(14,4) NOT NULL CHECK (cost_original_usd >= 0),
    pieces_per_bundle int NOT NULL DEFAULT 1 CHECK (pieces_per_bundle > 0),
    -- Precio persistido: historial y auditoria (§6).
    sale_price_bs     numeric(14,2) NOT NULL CHECK (sale_price_bs >= 0),
    is_current        boolean NOT NULL DEFAULT false,
    created_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT supplier_references_doc_uk UNIQUE (document_id, supplier_code)
);
CREATE UNIQUE INDEX supplier_references_current_uk
    ON supplier_references (product_id) WHERE is_current;
CREATE INDEX supplier_references_code_idx ON supplier_references (supplier_code);

CREATE TABLE price_history (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_reference_id bigint NOT NULL REFERENCES supplier_references(id) ON DELETE CASCADE,
    old_sale_price_bs     numeric(14,2),
    new_sale_price_bs     numeric(14,2) NOT NULL,
    changed_by            bigint REFERENCES users(id),
    changed_at            timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX price_history_reference_idx ON price_history (supplier_reference_id, changed_at DESC);

-- ── Stock y reservas ────────────────────────────────────────────────────────
CREATE TABLE stock (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id     bigint NOT NULL REFERENCES master_products(id),
    location_type  text NOT NULL CHECK (location_type IN ('MAIN_STORE','REGIONAL_DISTRIBUTOR','IN_TRANSIT')),
    distributor_id bigint REFERENCES regional_distributors(id),
    quantity       int NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT stock_location_chk CHECK (
        (location_type = 'REGIONAL_DISTRIBUTOR' AND distributor_id IS NOT NULL) OR
        (location_type <> 'REGIONAL_DISTRIBUTOR' AND distributor_id IS NULL))
);
CREATE UNIQUE INDEX stock_loc_uk ON stock (product_id, location_type, coalesce(distributor_id, 0));

CREATE TABLE reservations (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id bigint NOT NULL REFERENCES customers(id),
    product_id  bigint NOT NULL REFERENCES master_products(id),
    quantity    int NOT NULL CHECK (quantity > 0),
    status      text NOT NULL DEFAULT 'PENDING'
                CHECK (status IN ('PENDING','CONFIRMED','EXPIRED','CANCELLED')),
    expires_at  timestamptz NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX reservations_expiry_idx ON reservations (status, expires_at);

-- ── Ventas, credito, muestras, cobros ───────────────────────────────────────
CREATE TABLE orders (
    id                        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id               bigint NOT NULL REFERENCES customers(id),
    distributor_id            bigint REFERENCES regional_distributors(id),
    type                      text NOT NULL CHECK (type IN ('SALE','CREDIT','SAMPLE')),
    status                    text NOT NULL DEFAULT 'PENDING'
                              CHECK (status IN ('PENDING','CONFIRMED','DELIVERED','CANCELLED')),
    -- Facturacion fuera de la app (§4). Solo referencia opcional.
    reference_factura_externa text,
    -- Idempotencia de sincronizacion offline.
    client_uuid               uuid UNIQUE,
    created_at                timestamptz NOT NULL DEFAULT now(),
    updated_at                timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX orders_customer_idx    ON orders (customer_id, created_at DESC);
CREATE INDEX orders_distributor_idx ON orders (distributor_id, status);

CREATE TABLE order_lines (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id      bigint NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id    bigint NOT NULL REFERENCES master_products(id),
    quantity      int NOT NULL CHECK (quantity > 0),
    unit_price_bs numeric(14,2) NOT NULL CHECK (unit_price_bs >= 0),
    line_total_bs numeric(16,2) GENERATED ALWAYS AS (quantity * unit_price_bs) STORED
);
CREATE INDEX order_lines_order_idx ON order_lines (order_id);

CREATE TABLE credit_requests (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id         bigint NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
    status           text NOT NULL DEFAULT 'PENDING'
                     CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    approved_by      bigint REFERENCES users(id),
    approval_date    timestamptz,
    rejection_reason text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT credit_requests_decision_chk CHECK (
        (status = 'PENDING'  AND approved_by IS NULL AND approval_date IS NULL) OR
        (status = 'APPROVED' AND approved_by IS NOT NULL AND approval_date IS NOT NULL) OR
        (status = 'REJECTED' AND rejection_reason IS NOT NULL))
);

CREATE TABLE samples (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id    bigint NOT NULL REFERENCES customers(id),
    product_id     bigint NOT NULL REFERENCES master_products(id),
    distributor_id bigint REFERENCES regional_distributors(id),
    quantity       int NOT NULL CHECK (quantity > 0),
    status         text NOT NULL DEFAULT 'CONSIGNMENT'
                   CHECK (status IN ('CONSIGNMENT','SOLD','RETURNED')),
    delivered_at   timestamptz,
    returned_at    timestamptz,
    client_uuid    uuid UNIQUE,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE payments (
    id                         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id                bigint NOT NULL REFERENCES customers(id),
    order_id                   bigint REFERENCES orders(id),
    amount_bs                  numeric(14,2) NOT NULL CHECK (amount_bs > 0),
    method                     text NOT NULL CHECK (method IN ('CASH','QR','TRANSFER')),
    received_by_distributor_id bigint REFERENCES regional_distributors(id),
    payment_date               timestamptz NOT NULL DEFAULT now(),
    reference                  text,
    client_uuid                uuid UNIQUE,
    created_at                 timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX payments_customer_idx ON payments (customer_id, payment_date DESC);

CREATE TABLE custody_logs (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id       bigint NOT NULL REFERENCES orders(id),
    distributor_id bigint NOT NULL REFERENCES regional_distributors(id),
    action         text NOT NULL CHECK (action IN ('DELIVERY','COLLECTION','RETURN')),
    pin_verified   boolean NOT NULL,
    logged_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX custody_logs_order_idx ON custody_logs (order_id);

CREATE TABLE inventory_movements (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id     bigint NOT NULL REFERENCES master_products(id),
    location_type  text NOT NULL CHECK (location_type IN ('MAIN_STORE','REGIONAL_DISTRIBUTOR','IN_TRANSIT')),
    distributor_id bigint REFERENCES regional_distributors(id),
    movement_type  text NOT NULL CHECK (movement_type IN ('ENTRY','EXIT','REENTRY','TRANSFER')),
    quantity       int NOT NULL CHECK (quantity > 0),
    reference_id   bigint,
    created_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX inventory_movements_product_idx ON inventory_movements (product_id, created_at DESC);

-- ── updated_at ──────────────────────────────────────────────────────────────
CREATE TRIGGER trg_customers_updated        BEFORE UPDATE ON customers         FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_regional_distributors_updated BEFORE UPDATE ON regional_distributors FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_users_updated            BEFORE UPDATE ON users             FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_master_products_updated  BEFORE UPDATE ON master_products   FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_import_documents_updated BEFORE UPDATE ON import_documents  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_stock_updated            BEFORE UPDATE ON stock             FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_reservations_updated     BEFORE UPDATE ON reservations      FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_orders_updated           BEFORE UPDATE ON orders            FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_credit_requests_updated  BEFORE UPDATE ON credit_requests   FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_samples_updated          BEFORE UPDATE ON samples           FOR EACH ROW EXECUTE FUNCTION set_updated_at();
