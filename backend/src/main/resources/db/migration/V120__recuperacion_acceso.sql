-- V2-FN (V2-DA-134): credenciales temporales de recuperación, globales como usuario y sin RLS.
CREATE TABLE recuperacion_acceso (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id bigint NOT NULL,
    token_hash char(64) NOT NULL,
    creado_en timestamptz NOT NULL,
    expira_en timestamptz NOT NULL,
    usado_en timestamptz,
    CONSTRAINT recuperacion_acceso_usuario_fk FOREIGN KEY (usuario_id)
        REFERENCES usuario(id) ON DELETE CASCADE,
    CONSTRAINT recuperacion_acceso_token_unico UNIQUE (token_hash),
    CONSTRAINT recuperacion_acceso_expira_tras_creacion CHECK (expira_en > creado_en)
);

CREATE INDEX recuperacion_acceso_usuario_creado_idx
    ON recuperacion_acceso (usuario_id, creado_en);

REVOKE ALL ON recuperacion_acceso FROM "${rolAplicacion}";
GRANT SELECT, INSERT, UPDATE, DELETE ON recuperacion_acceso TO "${rolAplicacion}";
