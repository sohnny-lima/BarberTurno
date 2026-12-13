-- V2-UX4 (V2-DA-179): foto opcional del profesional, aislada por negocio y fuera de la fila del perfil.
ALTER TABLE barbero ADD COLUMN foto_version varchar(16),
    ADD CONSTRAINT barbero_foto_version_formato CHECK (foto_version ~ '^[0-9a-f]{16}$');

CREATE TABLE barbero_foto (
    negocio_id bigint NOT NULL DEFAULT app_negocio_actual(),
    barbero_id bigint NOT NULL,
    contenido bytea NOT NULL,
    actualizado_en timestamptz NOT NULL,
    CONSTRAINT barbero_foto_pk PRIMARY KEY (negocio_id, barbero_id),
    CONSTRAINT barbero_foto_negocio_fk FOREIGN KEY (negocio_id) REFERENCES negocio(id),
    CONSTRAINT barbero_foto_barbero_fk FOREIGN KEY (negocio_id, barbero_id)
        REFERENCES barbero(negocio_id, id) ON DELETE CASCADE,
    CONSTRAINT barbero_foto_tamano CHECK (octet_length(contenido) BETWEEN 1 AND 307200)
);
ALTER TABLE barbero_foto ENABLE ROW LEVEL SECURITY;
ALTER TABLE barbero_foto FORCE ROW LEVEL SECURITY;
CREATE POLICY barbero_foto_aislamiento ON barbero_foto
    USING (negocio_id = app_negocio_actual()) WITH CHECK (negocio_id = app_negocio_actual());
REVOKE ALL ON barbero_foto FROM "${rolAplicacion}";
GRANT SELECT, INSERT, DELETE ON barbero_foto TO "${rolAplicacion}";
GRANT UPDATE (contenido, actualizado_en) ON barbero_foto TO "${rolAplicacion}";
