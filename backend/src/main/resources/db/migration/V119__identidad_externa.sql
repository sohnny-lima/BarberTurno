-- V2-ACC E11: Identidades externas y acceso con Google (V2-DA-127).
-- Tabla de plataforma sin RLS; solo DML para el rol de la aplicación (V2-DA-26).
CREATE TABLE identidad_externa (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id bigint NOT NULL,
    proveedor varchar(32) NOT NULL,
    sujeto varchar(255) NOT NULL,
    correo_proveedor varchar(254) NOT NULL,
    creado_en timestamptz NOT NULL,
    ultimo_uso_en timestamptz NOT NULL,
    CONSTRAINT identidad_externa_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT identidad_externa_proveedor_valido CHECK (proveedor IN ('GOOGLE')),
    CONSTRAINT identidad_externa_proveedor_sujeto_uk UNIQUE (proveedor, sujeto),
    CONSTRAINT identidad_externa_usuario_proveedor_uk UNIQUE (usuario_id, proveedor)
);

-- Permisos DML de plataforma para el rol de la aplicación; sin propiedad ni DDL.
REVOKE ALL ON identidad_externa FROM "${rolAplicacion}";
GRANT SELECT, INSERT, UPDATE, DELETE ON identidad_externa TO "${rolAplicacion}";

-- Contraseña opcional: cuentas registradas exclusivamente con proveedor externo no poseen hash.
ALTER TABLE usuario ALTER COLUMN password_hash DROP NOT NULL;

-- Auditoría de plataforma ampliada con VINCULAR_GOOGLE (destino coherente: usuario objetivo sin negocio).
ALTER TABLE auditoria_plataforma
    DROP CONSTRAINT auditoria_plataforma_accion_valida,
    DROP CONSTRAINT auditoria_plataforma_destino_coherente,
    ADD CONSTRAINT auditoria_plataforma_accion_valida CHECK (accion IN
        ('CREAR_NEGOCIO', 'LISTAR_NEGOCIOS', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO',
         'RESTABLECER_PASSWORD', 'REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
         'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP', 'VINCULAR_GOOGLE')),
    ADD CONSTRAINT auditoria_plataforma_destino_coherente CHECK (
        (accion = 'LISTAR_NEGOCIOS' AND negocio_id IS NULL AND objetivo_id IS NULL) OR
        (accion IN ('CREAR_NEGOCIO', 'SUSPENDER_NEGOCIO', 'REACTIVAR_NEGOCIO',
                   'REENVIAR_INVITACION_PROPIETARIO', 'REVOCAR_INVITACION_PROPIETARIO',
                   'REGISTRAR_CANAL_WHATSAPP', 'DESCONECTAR_CANAL_WHATSAPP')
         AND negocio_id IS NOT NULL AND objetivo_id IS NULL) OR
        (accion IN ('RESTABLECER_PASSWORD', 'VINCULAR_GOOGLE') AND negocio_id IS NULL AND objetivo_id IS NOT NULL));
