package pe.barberturno.common.tenancy;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pruebas de esquema para la tabla identidad_externa, contraseña opcional y auditoría (V2-DA-127).
 * Verifica que el rol operativo no posee DDL y que las restricciones de plataforma se aplican estrictamente.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class IdentidadExternaEsquemaIT extends TenancyPruebaBase {

    @Test
    void v119_identidadExternaSinRls_permisosMinimosYRestriccionesComoAplicacion() {
        enNegocio(1L, () -> {
            var datos = DatosNegocioPrueba.crear(jdbc, "id-ext");
            IdentidadExternaEsquemaPruebas.comprobar(jdbc, datos.cliente(), datos.admin());
            return null;
        });
    }

    @Test
    void v119_usuarioPasswordHashNulo_admitidoEnEsquema() {
        enNegocio(1L, () -> {
            Long usuarioId = jdbc.queryForObject("""
                    INSERT INTO usuario (nombre, correo, telefono, password_hash, rol, privacidad_aceptada_en, creado_en, actualizado_en)
                    VALUES ('Cliente Sin Password', 'sin-password@ejemplo.test', '999888777', NULL, 'CLIENTE',
                            CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    RETURNING id
                    """, Long.class);
            assertThat(usuarioId).isNotNull();
            String hash = jdbc.queryForObject("SELECT password_hash FROM usuario WHERE id=?", String.class, usuarioId);
            assertThat(hash).isNull();
            return null;
        });
    }

    @Test
    void v119_auditoriaPlataforma_vincularGoogleDestinoCoherente() {
        enNegocio(1L, () -> {
            var datos = DatosNegocioPrueba.crear(jdbc, "audit-ext");

            // Destino coherente para VINCULAR_GOOGLE: negocio_id nulo y objetivo_id no nulo
            int insertados = jdbc.update("""
                    INSERT INTO auditoria_plataforma (actor_id, accion, negocio_id, objetivo_id, creado_en)
                    VALUES (?, 'VINCULAR_GOOGLE', NULL, ?, CURRENT_TIMESTAMP)
                    """, datos.cliente(), datos.cliente());
            assertThat(insertados).isEqualTo(1);

            // Incoherente: VINCULAR_GOOGLE con negocio_id no nulo
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO auditoria_plataforma (actor_id, accion, negocio_id, objetivo_id, creado_en)
                    VALUES (?, 'VINCULAR_GOOGLE', 1, ?, CURRENT_TIMESTAMP)
                    """, datos.cliente(), datos.cliente()))
                    .isInstanceOf(DataAccessException.class)
                    .satisfies(fallo -> {
                        var causa = (PSQLException) ((DataAccessException) fallo).getMostSpecificCause();
                        assertThat(causa.getSQLState()).isEqualTo("23514");
                        assertThat(causa.getServerErrorMessage().getConstraint()).isEqualTo("auditoria_plataforma_destino_coherente");
                    });

            // Incoherente: VINCULAR_GOOGLE sin objetivo_id
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO auditoria_plataforma (actor_id, accion, negocio_id, objetivo_id, creado_en)
                    VALUES (?, 'VINCULAR_GOOGLE', NULL, NULL, CURRENT_TIMESTAMP)
                    """, datos.cliente()))
                    .isInstanceOf(DataAccessException.class)
                    .satisfies(fallo -> {
                        var causa = (PSQLException) ((DataAccessException) fallo).getMostSpecificCause();
                        assertThat(causa.getSQLState()).isEqualTo("23514");
                        assertThat(causa.getServerErrorMessage().getConstraint()).isEqualTo("auditoria_plataforma_destino_coherente");
                    });

            return null;
        });
    }
}
