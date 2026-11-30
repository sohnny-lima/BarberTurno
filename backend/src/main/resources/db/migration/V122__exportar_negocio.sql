-- V2-SAAS fase 2 (V2-DA-157): auditoría de la exportación lógica de un negocio por la plataforma.
ALTER TABLE auditoria_plataforma DROP CONSTRAINT auditoria_plataforma_accion_valida;
ALTER TABLE auditoria_plataforma ADD CONSTRAINT auditoria_plataforma_accion_valida CHECK (accion IN
    ('CREAR_NEGOCIO', 'LISTAR_NEGOCIOS', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO', 'RESTABLECER_PASSWORD',
     'REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
     'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP', 'VINCULAR_GOOGLE',
     'INICIAR_PRUEBA', 'CAMBIAR_PLAN', 'REGISTRAR_PAGO', 'EXPORTAR_NEGOCIO'));
ALTER TABLE auditoria_plataforma DROP CONSTRAINT auditoria_plataforma_destino_coherente;
ALTER TABLE auditoria_plataforma ADD CONSTRAINT auditoria_plataforma_destino_coherente CHECK (
    (accion = 'LISTAR_NEGOCIOS' AND negocio_id IS NULL AND objetivo_id IS NULL) OR
    (accion IN ('CREAR_NEGOCIO', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL) OR
    (accion IN ('REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
        'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL) OR
    (accion IN ('RESTABLECER_PASSWORD', 'VINCULAR_GOOGLE') AND negocio_id IS NULL AND objetivo_id IS NOT NULL) OR
    (accion IN ('INICIAR_PRUEBA', 'CAMBIAR_PLAN', 'REGISTRAR_PAGO', 'EXPORTAR_NEGOCIO')
        AND negocio_id IS NOT NULL AND objetivo_id IS NULL)
);
