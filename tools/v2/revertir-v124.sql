-- Ejecutar con la aplicación detenida y el rol propietario, antes de volver al jar anterior.
-- Borra las fotos de los profesionales; el resto de los perfiles no cambia.
BEGIN;
DROP TABLE IF EXISTS barbero_foto;
ALTER TABLE barbero DROP COLUMN IF EXISTS foto_version;
DELETE FROM flyway_schema_history WHERE version = '124';
COMMIT;
