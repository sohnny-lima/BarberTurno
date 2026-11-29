CREATE TABLE suscripcion (
    negocio_id bigint PRIMARY KEY,
    plan varchar(10) NOT NULL,
    modalidad varchar(10) NOT NULL,
    prueba_inicio timestamptz,
    prueba_fin timestamptz,
    periodo_fin timestamptz,
    cancelada boolean NOT NULL DEFAULT false,
    prueba_por bigint,
    creada_en timestamptz NOT NULL,
    actualizada_en timestamptz NOT NULL,
    CONSTRAINT suscripcion_negocio_fk FOREIGN KEY (negocio_id) REFERENCES negocio(id),
    CONSTRAINT suscripcion_prueba_por_fk FOREIGN KEY (prueba_por) REFERENCES usuario(id),
    CONSTRAINT suscripcion_plan_valido CHECK (plan IN ('PLUS', 'PRO')),
    CONSTRAINT suscripcion_modalidad_valida CHECK (modalidad IN ('PILOTO', 'PRUEBA', 'PAGADA')),
    CONSTRAINT suscripcion_prueba_coherente CHECK (modalidad <> 'PRUEBA'
        OR (prueba_inicio IS NOT NULL AND prueba_fin > prueba_inicio)),
    CONSTRAINT suscripcion_pagada_coherente CHECK (modalidad <> 'PAGADA' OR periodo_fin IS NOT NULL)
);
-- Una prueba gratuita por cuenta también en el esquema (defensa en profundidad, revisión g168-2).
CREATE UNIQUE INDEX suscripcion_prueba_por_uk ON suscripcion (prueba_por) WHERE prueba_por IS NOT NULL;
INSERT INTO suscripcion (negocio_id, plan, modalidad, creada_en, actualizada_en)
SELECT id, 'PRO', 'PILOTO', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP FROM negocio;

-- V2-DA-144: todo negocio nace PILOTO (plataforma, demostración, piloto); el alta del dueño lo cambia a PRUEBA
-- en la misma transacción. Garantiza que no exista un negocio sin suscripción.
CREATE FUNCTION suscripcion_piloto_inicial() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO suscripcion (negocio_id, plan, modalidad, creada_en, actualizada_en)
    VALUES (NEW.id, 'PRO', 'PILOTO', NEW.creado_en, NEW.creado_en)
    ON CONFLICT (negocio_id) DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER negocio_suscripcion_inicial AFTER INSERT ON negocio
    FOR EACH ROW EXECUTE FUNCTION suscripcion_piloto_inicial();

CREATE TABLE pago_suscripcion (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    negocio_id bigint NOT NULL,
    plan varchar(10) NOT NULL,
    meses smallint NOT NULL,
    monto_centimos integer NOT NULL,
    moneda char(3) NOT NULL DEFAULT 'PEN',
    periodo_inicio timestamptz NOT NULL,
    periodo_fin timestamptz NOT NULL,
    medio varchar(15) NOT NULL,
    referencia varchar(80),
    registrado_por bigint NOT NULL,
    registrado_en timestamptz NOT NULL,
    CONSTRAINT pago_suscripcion_negocio_fk FOREIGN KEY (negocio_id) REFERENCES negocio(id),
    CONSTRAINT pago_suscripcion_registrado_fk FOREIGN KEY (registrado_por) REFERENCES usuario(id),
    CONSTRAINT pago_suscripcion_plan_valido CHECK (plan IN ('PLUS', 'PRO')),
    CONSTRAINT pago_suscripcion_meses_rango CHECK (meses BETWEEN 1 AND 12),
    CONSTRAINT pago_suscripcion_monto_positivo CHECK (monto_centimos > 0),
    CONSTRAINT pago_suscripcion_periodo_valido CHECK (periodo_fin > periodo_inicio),
    CONSTRAINT pago_suscripcion_medio_valido CHECK (medio IN ('YAPE', 'PLIN', 'TRANSFERENCIA', 'EFECTIVO', 'OTRO'))
);
CREATE INDEX pago_suscripcion_negocio_ix ON pago_suscripcion (negocio_id, registrado_en DESC);

ALTER TABLE auditoria_plataforma DROP CONSTRAINT auditoria_plataforma_accion_valida;
ALTER TABLE auditoria_plataforma ADD CONSTRAINT auditoria_plataforma_accion_valida CHECK (accion IN
    ('CREAR_NEGOCIO', 'LISTAR_NEGOCIOS', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO', 'RESTABLECER_PASSWORD',
     'REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
     'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP', 'VINCULAR_GOOGLE',
     'INICIAR_PRUEBA', 'CAMBIAR_PLAN', 'REGISTRAR_PAGO'));
ALTER TABLE auditoria_plataforma DROP CONSTRAINT auditoria_plataforma_destino_coherente;
ALTER TABLE auditoria_plataforma ADD CONSTRAINT auditoria_plataforma_destino_coherente CHECK (
    (accion = 'LISTAR_NEGOCIOS' AND negocio_id IS NULL AND objetivo_id IS NULL) OR
    (accion IN ('CREAR_NEGOCIO', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL) OR
    (accion IN ('REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
        'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL) OR
    (accion IN ('RESTABLECER_PASSWORD', 'VINCULAR_GOOGLE') AND negocio_id IS NULL AND objetivo_id IS NOT NULL) OR
    (accion IN ('INICIAR_PRUEBA', 'CAMBIAR_PLAN', 'REGISTRAR_PAGO')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL)
);

REVOKE DELETE ON suscripcion, pago_suscripcion FROM "${rolAplicacion}";
-- El histórico de pagos es inmutable para la aplicación (revisión Codex 175-1).
REVOKE UPDATE ON pago_suscripcion FROM "${rolAplicacion}";
GRANT SELECT, INSERT, UPDATE ON suscripcion TO "${rolAplicacion}";
GRANT SELECT, INSERT ON pago_suscripcion TO "${rolAplicacion}";
GRANT USAGE, SELECT ON SEQUENCE pago_suscripcion_id_seq TO "${rolAplicacion}";
