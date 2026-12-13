package pe.barberturno.common.tenancy;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** V124 sobre una V123 con datos: conserva perfiles, limita permisos, borra en cascada y se puede revertir. */
class FotoBarberoMigracionIT extends MigracionPruebaBase {
    @Test void v124_conservaDatos_aisla_yReversionRepetida() throws Exception {
        var anterior = flyway("123"); anterior.clean(); anterior.migrate();
        long barbero;
        try (var con = conexion(false)) {
            contexto(con, 1L);
            barbero = DatosNegocioPrueba.crear(jdbc(con), "v124").barbero();
            con.commit();
        }
        var completa = flyway(null); completa.migrate(); comprobarMigracionCompleta(completa);
        try (var con = conexion(false)) {
            contexto(con, 1L); var j = jdbc(con);
            assertThat(j.queryForObject("select foto_version from barbero where id=?", String.class, barbero)).isNull();
            assertThat(j.update("insert into barbero_foto(barbero_id,contenido,actualizado_en) values (?,?,current_timestamp)", barbero, new byte[] {1})).isOne();
            assertThat(j.update("update barbero set foto_version='0123456789abcdef' where id=?", barbero)).isOne();
            assertThat(j.queryForObject("select has_column_privilege(current_user,'barbero_foto','negocio_id','UPDATE')", Boolean.class)).isFalse();
            assertThat(j.queryForObject("select relrowsecurity and relforcerowsecurity from pg_class where oid='barbero_foto'::regclass", Boolean.class)).isTrue();
            con.commit();
        }
        try (var con = conexion(true)) {
            contexto(con, 1L); var j = jdbc(con);
            for (String tabla : new String[] {"notificacion", "auditoria_reserva", "reserva", "bloqueo", "jornada", "barbero"}) {
                j.update("delete from " + tabla);
            }
            assertThat(j.queryForObject("select count(*) from barbero_foto", Integer.class)).isZero();
            con.rollback();
        }
        for (String invalido : new String[] {
                "update barbero set foto_version='NO-ES-HEX' where id=" + barbero,
                "update barbero_foto set contenido=''::bytea",
                "update barbero_foto set contenido=decode(repeat('00',307201),'hex')"}) {
            try (var con = conexion(false)) {
                contexto(con, 1L); var j = jdbc(con);
                assertThatThrownBy(() -> j.update(invalido)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
                con.rollback();
            }
        }
        String reversion = Files.readString(Path.of("../tools/v2/revertir-v124.sql"));
        try (var con = conexion(true); var sentencia = con.createStatement()) {
            sentencia.execute(reversion); sentencia.execute(reversion);
            var j = jdbc(con);
            assertThat(j.queryForObject("select to_regclass('public.barbero_foto') is null", Boolean.class)).isTrue();
            assertThat(j.queryForObject("select count(*) from flyway_schema_history where version='124'", Integer.class)).isZero();
            contexto(con, 1L);
            assertThat(j.queryForObject("select count(*) from barbero where id=?", Integer.class, barbero)).isOne();
            con.commit();
        }
        completa.migrate(); comprobarMigracionCompleta(completa);
    }
}
