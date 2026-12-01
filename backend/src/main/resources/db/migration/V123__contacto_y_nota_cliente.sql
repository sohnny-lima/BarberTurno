-- V2-UX3: contacto público opcional y preferencias locales para el equipo.
ALTER TABLE negocio ADD COLUMN whatsapp_publico varchar(9),
    ADD CONSTRAINT negocio_whatsapp_publico_formato CHECK (whatsapp_publico ~ '^9[0-9]{8}$');

ALTER TABLE cliente ADD COLUMN nota_equipo varchar(500),
    ADD COLUMN nota_actualizada_en timestamptz,
    ADD COLUMN nota_actualizada_por bigint,
    ADD CONSTRAINT cliente_nota_actualizada_por_fk FOREIGN KEY (nota_actualizada_por)
        REFERENCES usuario(id) ON DELETE SET NULL;

GRANT UPDATE (whatsapp_publico) ON negocio TO "${rolAplicacion}";
GRANT UPDATE (nota_equipo, nota_actualizada_en, nota_actualizada_por)
    ON cliente TO "${rolAplicacion}";
