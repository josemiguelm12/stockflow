-- A4: historial de auditoría inmutable (RF-AUD-01 a RF-AUD-07). Migración aditiva: V1-V5 no se tocan.
--
-- Sin claves foráneas a propósito: el historial debe sobrevivir a la entidad y al usuario a los que se refiere
-- (entity_id es polimórfico y actor_user_id no puede provocar borrado en cascada ni bloquear limpiezas).
-- previous_value / new_value son JSONB con campos de una lista cerrada que fija la aplicación (AuditAction); nunca
-- se serializan entidades completas ni se guardan contraseñas, hashes, tokens o contenido binario.

CREATE TABLE audit_logs (
    id uuid PRIMARY KEY,
    actor_user_id uuid NOT NULL,
    action varchar(48) NOT NULL,
    entity_type varchar(32) NOT NULL,
    entity_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL,
    previous_value jsonb NOT NULL,
    new_value jsonb NOT NULL,
    CONSTRAINT ck_audit_logs_action CHECK (action IN (
        'PERMISSION_REQUEST_APPROVED', 'PERMISSION_REQUEST_REJECTED',
        'DOCUMENT_UPLOADED', 'DOCUMENT_DELETED',
        'USER_ROLE_CHANGED', 'USER_DEACTIVATED', 'USER_REACTIVATED',
        'PASSWORD_RESET_COMPLETED_BY_SELF', 'PASSWORD_RESET_FORCED_BY_ADMIN')),
    CONSTRAINT ck_audit_logs_entity_type CHECK (entity_type IN ('PERMISSION_REQUEST', 'DOCUMENT', 'USER')),
    CONSTRAINT ck_audit_logs_values_are_objects CHECK (
        jsonb_typeof(previous_value) = 'object' AND jsonb_typeof(new_value) = 'object')
);

-- Filtros de la consulta administrativa; todos terminan en el orden de lectura (occurred_at DESC, id DESC).
CREATE INDEX ix_audit_logs_occurred ON audit_logs (occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_actor_occurred ON audit_logs (actor_user_id, occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_entity_type_occurred ON audit_logs (entity_type, occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_id, occurred_at DESC);

-- Inmutabilidad también en la base: ninguna sentencia UPDATE/DELETE puede alterar el historial.
CREATE FUNCTION audit_logs_reject_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only: % is not allowed', TG_OP USING ERRCODE = 'integrity_constraint_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_reject_change();
