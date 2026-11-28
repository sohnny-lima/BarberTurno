package pe.barberturno.common.tenancy;

import java.util.List;
import org.postgresql.util.PSQLException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Contrato SQL, restricciones y permisos de la tabla identidad_externa (V2-DA-127).
 * Verificaciones ejecutadas con el rol de la aplicación (barberturno_v2_app).
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
final class IdentidadExternaEsquemaPruebas {

    private IdentidadExternaEsquemaPruebas() {
    }

    /**
     * Comprueba estructura, restricciones de unicidad, checks y permisos DML de identidad_externa.
     * @param jdbc plantilla JDBC conectada con el rol operativo
     * @param usuarioId identificador de un usuario persistido válido
     * @param segundoUsuarioId identificador de un segundo usuario persistido válido para probar colisión de sujeto
     */
    static void comprobar(JdbcTemplate jdbc, long usuarioId, long segundoUsuarioId) {
        // Tabla de plataforma sin RLS
        assertThat(jdbc.queryForObject(
                "select relrowsecurity or relforcerowsecurity from pg_class where oid='identidad_externa'::regclass",
                Boolean.class)).isFalse();

        // Permisos DML del rol de la aplicación: SELECT, INSERT, UPDATE, DELETE permitidos; DDL o TRUNCATE denegados
        for (String permiso : List.of("SELECT", "INSERT", "UPDATE", "DELETE", "TRUNCATE", "REFERENCES", "TRIGGER")) {
            assertThat(jdbc.queryForObject("select has_table_privilege(current_user, 'identidad_externa', ?)", Boolean.class, permiso))
                    .as("identidad_externa %s", permiso)
                    .isEqualTo(List.of("SELECT", "INSERT", "UPDATE", "DELETE").contains(permiso));
        }

        // Permisos de secuencia
        assertThat(jdbc.queryForObject("select has_sequence_privilege(current_user, 'identidad_externa_id_seq', 'USAGE, SELECT')", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select has_sequence_privilege(current_user, 'identidad_externa_id_seq', 'UPDATE')", Boolean.class)).isFalse();

        // Sin permisos de DDL en el esquema
        assertThat(jdbc.queryForObject("select has_schema_privilege(current_user, 'public', 'CREATE')", Boolean.class)).isFalse();

        // usuario.password_hash es anulable (V119)
        assertThat(jdbc.queryForMap("select is_nullable from information_schema.columns where table_name='usuario' and column_name='password_hash'"))
                .containsEntry("is_nullable", "YES");

        // auditoria_plataforma admite VINCULAR_GOOGLE
        for (String restriccion : List.of("auditoria_plataforma_accion_valida", "auditoria_plataforma_destino_coherente")) {
            assertThat(jdbc.queryForObject(
                    "select pg_get_constraintdef(oid) from pg_constraint where conrelid='auditoria_plataforma'::regclass and conname=?",
                    String.class, restriccion)).contains("VINCULAR_GOOGLE");
        }

        // Inserción inicial válida para comprobar restricciones de unicidad y check
        jdbc.update("""
                INSERT INTO identidad_externa (usuario_id, proveedor, sujeto, correo_proveedor, creado_en, ultimo_uso_en)
                VALUES (?, 'GOOGLE', 'sujeto-esquema-prueba', 'esquema@ejemplo.test', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, usuarioId);

        record Caso(long usuario, String proveedor, String sujeto, String correo, String sqlState, String restriccion) { }
        var casos = List.of(
                // Restricción UNIQUE (proveedor, sujeto): segundo usuario con el mismo sujeto de Google
                new Caso(segundoUsuarioId, "GOOGLE", "sujeto-esquema-prueba", "otro@ejemplo.test", "23505", "identidad_externa_proveedor_sujeto_uk"),
                // Restricción UNIQUE (usuario_id, proveedor): mismo usuario vinculando otro sujeto del mismo proveedor
                new Caso(usuarioId, "GOOGLE", "sujeto-distinto", "otro@ejemplo.test", "23505", "identidad_externa_usuario_proveedor_uk"),
                // Restricción CHECK proveedor: proveedor no contemplado
                new Caso(segundoUsuarioId, "FACEBOOK", "sujeto-facebook", "fb@ejemplo.test", "23514", "identidad_externa_proveedor_valido"),
                // Restricción FK usuario_id: usuario inexistente
                new Caso(-999L, "GOOGLE", "sujeto-sin-usuario", "sin@ejemplo.test", "23503", "identidad_externa_usuario_fk")
        );

        jdbc.execute((ConnectionCallback<Void>) conexion -> {
            for (var caso : casos) {
                var punto = conexion.setSavepoint();
                try (var consulta = conexion.prepareStatement("""
                        INSERT INTO identidad_externa (usuario_id, proveedor, sujeto, correo_proveedor, creado_en, ultimo_uso_en)
                        VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """)) {
                    consulta.setLong(1, caso.usuario());
                    consulta.setString(2, caso.proveedor());
                    consulta.setString(3, caso.sujeto());
                    consulta.setString(4, caso.correo());
                    PSQLException error = catchThrowableOfType(PSQLException.class, consulta::executeUpdate);
                    assertThat((Throwable) error).as(caso.restriccion()).isNotNull();
                    assertThat(error.getSQLState()).isEqualTo(caso.sqlState());
                    assertThat(error.getServerErrorMessage().getConstraint()).isEqualTo(caso.restriccion());
                } finally {
                    conexion.rollback(punto);
                    conexion.releaseSavepoint(punto);
                }
            }
            return null;
        });
    }
}
