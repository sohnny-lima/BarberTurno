package pe.barberturno.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import pe.barberturno.BarberTurnoApplication;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.MembresiaRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.users.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pruebas de integración en PostgreSQL ({@code barberturno_v2_test}) para la carga
 * del escenario piloto de Barbería Elegant y Barbería Kusi (V2-DA-152).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class DatosPilotoIT {

    private static final String CLAVE = "ClavePilotoPrueba32";

    @Test
    void cargaPiloto_validaPasswordCreaDosNegociosCompletosEsIdempotenteYUsaDatosFicticios() throws Exception {
        try (var c = new SpringApplicationBuilder(BarberTurnoApplication.class).run(
                "--spring.profiles.active=test,piloto",
                "--server.port=0",
                "--spring.main.banner-mode=off",
                "--logging.level.root=WARN",
                "--barberturno.admin.correo=",
                "--barberturno.admin.password=",
                "--barberturno.admin.nombre=",
                "--BT_PILOTO_PASSWORD=",
                "--barberturno.reloj-fijo=2026-09-28T09:00:00-05:00")) {
            var sql = c.getBean(JdbcNegocioPruebas.class);
            assertThat(sql.entorno().getRequiredProperty("spring.datasource.url"))
                    .endsWith("/barberturno_v2_test");
            assertThat(sql.queryForObject("select current_user", String.class))
                    .isEqualTo("barberturno_v2_app");

            var ejecutor = c.getBean(EjecutorEnNegocio.class);
            var usuarios = c.getBean(UsuarioRepository.class);
            var membresias = c.getBean(MembresiaRepository.class);
            var directorio = c.getBean(DirectorioNegocios.class);
            var barberos = c.getBean(BarberoRepository.class);
            var datos = c.getBean(DatosPilotoService.class);
            var encoder = c.getBean(PasswordEncoder.class);
            Instant ahora = c.getBean(Clock.class).instant();

            LimpiezaBaseDatos.limpiar(sql);
            try {
                // 1. Con contraseña vacía o en blanco no carga nada
                c.getBean(DatosPilotoRunner.class).run(new DefaultApplicationArguments());
                new DatosPilotoRunner(datos, ejecutor, "   ").run(new DefaultApplicationArguments());
                new DatosPilotoRunner(datos, ejecutor, null).run(new DefaultApplicationArguments());
                assertThat(sql.queryForObject(
                        "select count(*) from negocio where slug in ('elegant', 'kusi')", Long.class)).isZero();
                assertThat(sql.queryForObject("select count(*) from usuario", Long.class)).isZero();

                // 2. Contraseña débil rechaza sin mostrarla ni persistir datos
                String claveDebil = "debil12";
                assertThatThrownBy(() -> datos.preparar(claveDebil))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("RN-25")
                        .satisfies(error -> assertThat(error.getMessage()).doesNotContain(claveDebil));
                String soloLetras = "ClaveSinDigitos";
                assertThatThrownBy(() -> new DatosPilotoRunner(datos, ejecutor, soloLetras)
                        .run(new DefaultApplicationArguments()))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("RN-25")
                        .satisfies(error -> assertThat(error.getMessage()).doesNotContain(soloLetras));
                assertThat(sql.queryForObject(
                        "select count(*) from negocio where slug in ('elegant', 'kusi')", Long.class)).isZero();
                assertThat(sql.queryForObject("select count(*) from usuario", Long.class)).isZero();

                // 3. Ejecución con contraseña válida crea ambos negocios y sus recursos
                var runner = new DatosPilotoRunner(datos, ejecutor, CLAVE);
                runner.run(new DefaultApplicationArguments());

                assertThat(sql.queryForList(
                        "select slug from negocio where slug in ('elegant', 'kusi') order by slug", String.class))
                        .containsExactly("elegant", "kusi");
                assertThat(sql.queryForObject(
                        "select nombre from negocio where slug = 'elegant'", String.class))
                        .isEqualTo("Barbería Elegant");
                assertThat(sql.queryForObject(
                        "select nombre from negocio where slug = 'kusi'", String.class))
                        .isEqualTo("Barbería Kusi");
                for (String slug : List.of("elegant", "kusi")) {
                    assertThat(sql.queryForObject(
                            "select zona_horaria from negocio where slug = ?", String.class, slug))
                            .isEqualTo("America/Lima");
                }

                // 4. Todos los correos terminan en @ejemplo.test, todos los nombres llevan (ficticio)/(ficticia)
                //    y no hay teléfonos registrados
                assertThat(sql.queryForObject("select count(*) from usuario", Long.class))
                        .isEqualTo(18L);
                assertThat(sql.queryForObject(
                        "select count(*) from usuario where correo not like '%@ejemplo.test'", Long.class))
                        .isZero();
                assertThat(sql.queryForObject(
                        "select count(*) from usuario where telefono is not null", Long.class))
                        .isZero();
                for (String nombre : sql.queryForList("select nombre from usuario", String.class)) {
                    assertThat(nombre).satisfiesAnyOf(
                            n -> assertThat(n).endsWith("(ficticio)"),
                            n -> assertThat(n).endsWith("(ficticia)"));
                }

                long elegantId = directorio.buscar("elegant").orElseThrow();
                long kusiId = directorio.buscar("kusi").orElseThrow();

                // 5. Recuentos y estructura en cada negocio
                for (String slug : List.of("elegant", "kusi")) {
                    long negocioId = slug.equals("elegant") ? elegantId : kusiId;
                    assertThat(sql.queryForObject(
                            "select count(*) from membresia where negocio_id = ? and rol = 'PROPIETARIO' and estado = 'ACTIVA'",
                            Long.class, negocioId)).isEqualTo(1L);
                    assertThat(sql.queryForObject(
                            "select count(*) from membresia where negocio_id = ? and rol = 'ENCARGADO' and estado = 'ACTIVA'",
                            Long.class, negocioId)).isGreaterThanOrEqualTo(1L);
                    long barberosActivos = ejecutor.ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from barbero where activo = true", Long.class));
                    assertThat(barberosActivos).isBetween(2L, 3L);
                    long clientesActivos = ejecutor.ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from cliente where activo = true", Long.class));
                    assertThat(clientesActivos).isBetween(4L, 6L);

                    // Nombres locales con (ficticio)/(ficticia) y sin teléfonos
                    List<String> nombresClientes = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select nombre from cliente", String.class));
                    for (String nombre : nombresClientes) {
                        assertThat(nombre).satisfiesAnyOf(
                                n -> assertThat(n).endsWith("(ficticio)"),
                                n -> assertThat(n).endsWith("(ficticia)"));
                    }
                    List<String> nombresBarberos = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select nombre_visible from barbero", String.class));
                    for (String nombre : nombresBarberos) {
                        assertThat(nombre).satisfiesAnyOf(
                                n -> assertThat(n).endsWith("(ficticio)"),
                                n -> assertThat(n).endsWith("(ficticia)"));
                    }
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from cliente where telefono is not null", Long.class))).isZero();
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from barbero where telefono_contacto is not null", Long.class))).isZero();

                    // 4-6 servicios con descripciones (ficticio)
                    long totalServicios = ejecutor.ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from servicio where activo = true", Long.class));
                    assertThat(totalServicios).isBetween(4L, 6L);
                    List<String> descripciones = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select descripcion from servicio", String.class));
                    assertThat(descripciones).allMatch(d -> d.contains("(ficticio)"));

                    // Jornadas de lunes (1) a sábado (6)
                    List<Integer> diasJornada = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select distinct dia_semana from jornada order by dia_semana", Integer.class));
                    assertThat(diasJornada).containsExactly(1, 2, 3, 4, 5, 6);

                    // Un bloqueo de un barbero
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from bloqueo", Long.class))).isEqualTo(1L);

                    // Reservas pasadas en COMPLETADA, CANCELADA y NO_ASISTIO, y futuras en CONFIRMADA
                    List<String> estadosPasados = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select distinct estado from reserva where inicio < ?", String.class, java.sql.Timestamp.from(ahora)));
                    assertThat(estadosPasados).containsExactlyInAnyOrder(
                            "COMPLETADA", "CANCELADA", "NO_ASISTIO");
                    List<String> estadosFuturos = ejecutor.ejecutar(slug, () -> sql.queryForList(
                            "select distinct estado from reserva where inicio > ?", String.class, java.sql.Timestamp.from(ahora)));
                    assertThat(estadosFuturos).containsExactly("CONFIRMADA");
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from reserva where inicio > ? and estado = 'CONFIRMADA'",
                            Long.class, java.sql.Timestamp.from(ahora)))).isGreaterThanOrEqualTo(2L);
                }

                // 6. Servicios y horarios distintos entre Elegant y Kusi
                List<String> nombresServiciosElegant = ejecutor.ejecutar("elegant", () -> sql.queryForList(
                        "select nombre from servicio order by id", String.class));
                List<String> nombresServiciosKusi = ejecutor.ejecutar("kusi", () -> sql.queryForList(
                        "select nombre from servicio order by id", String.class));
                assertThat(nombresServiciosElegant).doesNotContainAnyElementsOf(nombresServiciosKusi);

                List<Integer> duracionesElegant = ejecutor.ejecutar("elegant", () -> sql.queryForList(
                        "select duracion_min from servicio order by id", Integer.class));
                List<Integer> duracionesKusi = ejecutor.ejecutar("kusi", () -> sql.queryForList(
                        "select duracion_min from servicio order by id", Integer.class));
                assertThat(duracionesElegant).doesNotContainAnyElementsOf(duracionesKusi);

                List<BigDecimal> preciosElegant = ejecutor.ejecutar("elegant", () -> sql.queryForList(
                        "select precio from servicio order by id", BigDecimal.class));
                List<BigDecimal> preciosKusi = ejecutor.ejecutar("kusi", () -> sql.queryForList(
                        "select precio from servicio order by id", BigDecimal.class));
                assertThat(preciosElegant).doesNotContainAnyElementsOf(preciosKusi);

                List<String> horariosElegant = ejecutor.ejecutar("elegant", () -> sql.queryForList(
                        "select distinct hora_inicio::text || '-' || hora_fin::text from jornada order by 1",
                        String.class));
                List<String> horariosKusi = ejecutor.ejecutar("kusi", () -> sql.queryForList(
                        "select distinct hora_inicio::text || '-' || hora_fin::text from jornada order by 1",
                        String.class));
                assertThat(horariosElegant).isNotEqualTo(horariosKusi);

                // 7. Persona compartida: Valeria Quispe (ficticia) -> ENCARGADA en Elegant, BARBERA en Kusi
                var valeria = usuarios.findByCorreo(DatosPilotoService.CORREO_VALERIA).orElseThrow();
                assertThat(valeria.getNombre()).isEqualTo("Valeria Quispe (ficticia)");
                assertThat(encoder.matches(CLAVE, valeria.getPasswordHash())).isTrue();
                assertThat(membresias.findByNegocioIdAndUsuarioId(elegantId, valeria.getId())
                        .filter(Membresia::isActiva).map(Membresia::getRol))
                        .hasValue(RolNegocio.ENCARGADO);
                assertThat(ejecutor.ejecutar("elegant", () -> barberos.buscarIdPorUsuario(valeria.getId())))
                        .isEmpty();
                assertThat(membresias.findByNegocioIdAndUsuarioId(kusiId, valeria.getId())
                        .filter(Membresia::isActiva).map(Membresia::getRol))
                        .hasValue(RolNegocio.BARBERO);
                assertThat(ejecutor.ejecutar("kusi", () -> barberos.buscarIdPorUsuario(valeria.getId())))
                        .isPresent();

                // 8. Cliente compartido: Diego Huamán (ficticio) -> ficha y reservas en ambos negocios
                var diego = usuarios.findByCorreo(DatosPilotoService.CORREO_DIEGO).orElseThrow();
                assertThat(diego.getNombre()).isEqualTo("Diego Huamán (ficticio)");
                for (String slug : List.of("elegant", "kusi")) {
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from cliente where usuario_id = ? and activo = true",
                            Long.class, diego.getId()))).isEqualTo(1L);
                    assertThat(ejecutor.<Long>ejecutar(slug, () -> sql.queryForObject(
                            "select count(*) from reserva r join cliente c on c.id = r.cliente_id where c.usuario_id = ?",
                            Long.class, diego.getId()))).isGreaterThanOrEqualTo(1L);
                }

                // 9. Idempotencia: segunda ejecución conserva exactamente los mismos recuentos y filas
                var huellaAntes = huella(sql, ejecutor);
                var recuentosAntes = recuentos(sql, ejecutor);
                runner.run(new DefaultApplicationArguments());
                new DatosPilotoRunner(datos, ejecutor, "OtraClavePilotoValida99")
                        .run(new DefaultApplicationArguments());
                assertThat(recuentos(sql, ejecutor)).isEqualTo(recuentosAntes);
                assertThat(huella(sql, ejecutor)).isEqualTo(huellaAntes);
            } finally {
                LimpiezaBaseDatos.limpiar(sql);
            }
        }
    }

    @Test
    void sinPiloto_oConProd_noExistenLosBeansDeCarga() {
        for (String perfiles : List.of("test", "dev", "demo", "piloto,prod")) {
            new ApplicationContextRunner()
                    .withUserConfiguration(DatosPilotoService.class, DatosPilotoRunner.class)
                    .withInitializer(c -> c.getEnvironment().setActiveProfiles(perfiles.split(",")))
                    .run(c -> assertThat(c).hasNotFailed()
                            .doesNotHaveBean(DatosPilotoService.class)
                            .doesNotHaveBean(DatosPilotoRunner.class));
        }
    }

    private Map<String, Long> recuentos(JdbcNegocioPruebas sql, EjecutorEnNegocio ejecutor) {
        var r = new LinkedHashMap<String, Long>();
        for (String tabla : List.of("usuario", "negocio", "membresia")) {
            r.put(tabla, sql.queryForObject("select count(*) from " + tabla, Long.class));
        }
        for (String slug : List.of("elegant", "kusi")) {
            for (String tabla : List.of("cliente", "servicio", "barbero", "jornada", "bloqueo",
                    "reserva", "auditoria_reserva", "notificacion")) {
                r.put(slug + ":" + tabla, ejecutor.ejecutar(slug,
                        () -> sql.queryForObject("select count(*) from " + tabla, Long.class)));
            }
        }
        return r;
    }

    private Map<String, Object> huella(JdbcNegocioPruebas sql, EjecutorEnNegocio ejecutor) {
        var r = new LinkedHashMap<String, Object>();
        for (String tabla : List.of("usuario", "negocio", "membresia")) {
            r.put(tabla, sql.queryForList("select * from " + tabla + " order by id"));
        }
        for (String slug : List.of("elegant", "kusi")) {
            for (String tabla : List.of("cliente", "servicio", "barbero", "jornada", "bloqueo",
                    "reserva", "auditoria_reserva", "notificacion")) {
                r.put(slug + ":" + tabla, ejecutor.ejecutar(slug,
                        () -> sql.queryForList("select * from " + tabla + " order by id")));
            }
        }
        return r;
    }
}
