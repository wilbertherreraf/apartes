-- ============================================================================
-- V4: usuario APPROVER de demostracion.
--   * Solo rol: no cuelga de customers ni de distribuidores
--     (users_role_target_chk de V1).
--   * Password: Cambiar123! (mismo BCrypt que el admin de V2). Cambiar en produccion.
--   * Idempotente por lower(email): no falla si el usuario ya existe.
-- ============================================================================
INSERT INTO users (email, password_hash, role, active)
SELECT 'aprobador@importadora.local',
       '$2a$10$aG9xXpjogvPaUdchRCQ9a.YO1asOSj/.ruv/yWoojNaxFxquUp2Cy',
       'APPROVER',
       true
WHERE NOT EXISTS (
    SELECT 1 FROM users WHERE lower(email) = lower('aprobador@importadora.local')
);
