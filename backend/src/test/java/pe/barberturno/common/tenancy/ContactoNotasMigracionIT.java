package pe.barberturno.common.tenancy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** V123: reversión real, idempotencia y reaplicación, exclusivamente en v2_migracion. */
class ContactoNotasMigracionIT extends MigracionPruebaBase {
    @Test void migrarRevertirDosVecesYReaplicar_conservaDatosPreviosYPermisos() throws Exception {
        var flyway = flyway("123"); flyway.clean(); flyway.migrate();
        try (var con = conexion(false)) {
            contexto(con, 1L); var j = jdbc(con);
            var d = DatosNegocioPrueba.crear(j, "v123");
            j.update("update negocio set whatsapp_publico='999111222' where id=1");
            j.update("update cliente set nota_equipo='Prefiere tijera',nota_actualizada_en=CURRENT_TIMESTAMP,nota_actualizada_por=? where id=?", d.admin(), d.ficha());
            assertThat(j.queryForObject("select has_column_privilege(current_user,'negocio','whatsapp_publico','UPDATE')", Boolean.class)).isTrue();
            assertThat(j.queryForObject("select has_column_privilege(current_user,'cliente','nota_equipo','UPDATE')", Boolean.class)).isTrue();
            con.commit();
        }
        String reversion = Files.readString(Path.of("../tools/v2/revertir-v123.sql"));
        try (var con = conexion(true); var sentencia = con.createStatement()) {
            sentencia.execute(reversion); sentencia.execute(reversion);
            var j = jdbc(con);
            assertThat(j.queryForObject("select count(*) from flyway_schema_history where version='123'", Integer.class)).isZero();
            assertThat(j.queryForObject("select count(*) from information_schema.columns where table_schema='public' and column_name in ('whatsapp_publico','nota_equipo','nota_actualizada_en','nota_actualizada_por')", Integer.class)).isZero();
            contexto(con, 1L);
            assertThat(j.queryForObject("select nombre from cliente", String.class)).isEqualTo("Cliente ficticio");
            con.commit();
        }
        flyway.migrate(); assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("123");
        try (var con = conexion(false)) {
            contexto(con, 1L);
            assertThat(jdbc(con).queryForObject("select nota_equipo from cliente", String.class)).isNull();
            con.rollback();
        }
    }
}
