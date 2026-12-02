-- ============================================================================
-- V5: distribuidor regional de demostracion + usuario DISTRIBUTOR.
--   * El DISTRIBUTOR cuelga de regional_distributors (users_role_target_chk).
--   * Password: Cambiar123! (mismo BCrypt que admin/approver). Cambiar en produccion.
--   * Idempotente por lower(name) y lower(email).
-- ============================================================================
INSERT INTO regional_distributors (name, zone)
SELECT 'Distribuidora Demo', 'Cochabamba'
WHERE NOT EXISTS (
    SELECT 1 FROM regional_distributors WHERE lower(name) = lower('Distribuidora Demo')
);

INSERT INTO users (email, password_hash, role, active, distributor_id)
SELECT 'distribuidor@importadora.local',
       '$2a$10$aG9xXpjogvPaUdchRCQ9a.YO1asOSj/.ruv/yWoojNaxFxquUp2Cy',
       'DISTRIBUTOR',
       true,
       d.id
FROM regional_distributors d
WHERE lower(d.name) = lower('Distribuidora Demo')
  AND NOT EXISTS (
    SELECT 1 FROM users WHERE lower(email) = lower('distribuidor@importadora.local')
);
