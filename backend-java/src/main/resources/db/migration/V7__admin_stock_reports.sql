-- V7: zona de cliente, umbral de bajo stock, cierre de reservas, settings y nota de movimiento.
-- Solo aditivo. No editar V1-V6.

ALTER TABLE customers ADD COLUMN zone text;
CREATE INDEX customers_zone_idx ON customers (zone) WHERE zone IS NOT NULL;

ALTER TABLE stock ADD COLUMN min_quantity int NOT NULL DEFAULT 0 CHECK (min_quantity >= 0);

ALTER TABLE inventory_movements ADD COLUMN note text;

ALTER TABLE reservations ADD COLUMN order_id bigint REFERENCES orders(id);
CREATE INDEX reservations_order_idx ON reservations (order_id);

ALTER TABLE reservations DROP CONSTRAINT reservations_status_check;
ALTER TABLE reservations ADD CONSTRAINT reservations_status_chk
    CHECK (status IN ('PENDING','CONFIRMED','EXPIRED','CANCELLED','FULFILLED'));

CREATE TABLE app_settings (
    key        text PRIMARY KEY,
    value      text NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO app_settings (key, value) VALUES ('reservation_ttl_hours', '72');
