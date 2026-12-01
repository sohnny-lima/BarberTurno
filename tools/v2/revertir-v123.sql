-- Ejecutar con la aplicación detenida y el rol propietario, antes de volver al jar anterior.
BEGIN;
ALTER TABLE cliente DROP COLUMN IF EXISTS nota_equipo,
    DROP COLUMN IF EXISTS nota_actualizada_en,
    DROP COLUMN IF EXISTS nota_actualizada_por;
ALTER TABLE negocio DROP COLUMN IF EXISTS whatsapp_publico;
DELETE FROM flyway_schema_history WHERE version = '123';
COMMIT;
