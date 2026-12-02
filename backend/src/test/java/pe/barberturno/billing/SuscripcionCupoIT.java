package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.scheduling.BarberoService;
import pe.barberturno.scheduling.dto.CrearBarberoDto;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

/** V2-DA-173: cupo efectivo, atomicidad comercial y carrera con el alta bajo RLS real. */
class SuscripcionCupoIT extends SuscripcionPruebaBase {
    @Autowired EjecutorEnNegocio ejecutor;
    @Autowired BarberoRepository barberos;
    @Autowired BarberoService profesionales;

    @ParameterizedTest
    @ValueSource(strings = {"PLAN", "PAGO", "PRUEBA"})
    void proConSeisActivos_rechazaPlus_sinPlanPagoNiAuditoriaParciales(String operacion) throws Exception {
        prepararActivos(6);
        var antes = jdbc.queryForMap("select * from suscripcion where negocio_id=?", negocio);
        var auditorias = jdbc.queryForList("select * from auditoria_plataforma order by id");
        var pagos = jdbc.queryForList("select * from pago_suscripcion order by id");
        var respuesta = operar(operacion);
        assertThat(respuesta.statusCode()).isEqualTo(422);
        var error = mapper.readTree(respuesta.body());
        assertThat(error.get("codigo").asString()).isEqualTo("LIMITE_BARBEROS_ACTIVOS");
        assertThat(error.get("detail").asString())
                .isEqualTo("Desactive barberos hasta dejar 5 activos antes de cambiar al plan PLUS.");
        assertThat(jdbc.queryForMap("select * from suscripcion where negocio_id=?", negocio)).isEqualTo(antes);
        assertThat(jdbc.queryForList("select * from auditoria_plataforma order by id")).isEqualTo(auditorias);
        assertThat(jdbc.queryForList("select * from pago_suscripcion order by id")).isEqualTo(pagos);
        assertThat(activos()).isEqualTo(6);
    }

    @ParameterizedTest
    @CsvSource({"PLAN,0", "PLAN,5", "PAGO,0", "PAGO,5", "PRUEBA,0", "PRUEBA,5"})
    void hastaCupoPlus_permiteLasTresOperaciones_yAudita(String operacion, int cantidad) throws Exception {
        prepararActivos(cantidad);
        long auditorias = jdbc.queryForObject("select count(*) from auditoria_plataforma", Long.class);
        var respuesta = operar(operacion);
        assertThat(respuesta.statusCode()).isEqualTo(operacion.equals("PAGO") ? 201 : 200);
        assertThat(jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, negocio))
                .isEqualTo("PLUS");
        assertThat(jdbc.queryForObject("select count(*) from auditoria_plataforma", Long.class)).isEqualTo(auditorias + 1);
        assertThat(jdbc.queryForObject("select count(*) from pago_suscripcion", Long.class))
                .isEqualTo(operacion.equals("PAGO") ? 1L : 0L);
        assertThat(activos()).isEqualTo(cantidad);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLAN", "PAGO", "PRUEBA"})
    void limitePropioMenorQuePlan_seAplicaTambienDesdePlataforma(String operacion) throws Exception {
        negocio = new TransactionTemplate(gestor).execute(tx -> {
            long id = jdbc.queryForObject("""
                    insert into negocio(slug,nombre,limite_barberos_activos,creado_en,actualizado_en)
                    values ('cupo-local','Negocio ficticio',2,?,?) returning id
                    """, Long.class, java.sql.Timestamp.from(reloj.instant()), java.sql.Timestamp.from(reloj.instant()));
            suscripciones.crearPiloto(id, reloj.instant());
            return id;
        });
        prepararActivos(3);
        var respuesta = operar(operacion);
        assertThat(respuesta.statusCode()).isEqualTo(422);
        assertThat(mapper.readTree(respuesta.body()).get("detail").asString())
                .isEqualTo("Desactive barberos hasta dejar 2 activos antes de cambiar al plan PLUS.");
        assertThat(jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, negocio))
                .isEqualTo("PRO");
    }

    /** Gemini g181: un id de la ruta inexistente o fuera de int4 responde 404, nunca 500. */
    @ParameterizedTest
    @CsvSource({"PLAN,999999", "PAGO,999999", "PRUEBA,999999",
            "PLAN,3000000000", "PAGO,3000000000", "PRUEBA,3000000000"})
    void negocioInexistenteOFueraDeRango_responde404SinCambios(String operacion, long id) throws Exception {
        prepararActivos(0);
        long auditorias = jdbc.queryForObject("select count(*) from auditoria_plataforma", Long.class);
        negocio = id;
        var respuesta = operar(operacion);
        assertThat(respuesta.statusCode()).isEqualTo(404);
        assertThat(mapper.readTree(respuesta.body()).get("codigo").asString()).isEqualTo("NO_ENCONTRADO");
        assertThat(jdbc.queryForObject("select count(*) from auditoria_plataforma", Long.class)).isEqualTo(auditorias);
        assertThat(jdbc.queryForObject("select count(*) from pago_suscripcion", Long.class)).isZero();
    }

    /** Gemini g181: los inactivos y los barberos de otro negocio no cuentan para el cupo del plan nuevo. */
    @ParameterizedTest
    @ValueSource(strings = {"PLAN", "PAGO", "PRUEBA"})
    void inactivosYOtroNegocio_noCuentanParaElCupo(String operacion) throws Exception {
        long principal = negocio;
        long otro = new TransactionTemplate(gestor).execute(tx -> {
            long id = jdbc.queryForObject("""
                    insert into negocio(slug,nombre,limite_barberos_activos,creado_en,actualizado_en)
                    values ('cupo-otro','Otro negocio ficticio',10,?,?) returning id
                    """, Long.class, java.sql.Timestamp.from(reloj.instant()), java.sql.Timestamp.from(reloj.instant()));
            suscripciones.crearPiloto(id, reloj.instant());
            return id;
        });
        negocio = otro;
        for (int i = 0; i < 6; i++) {
            var usuario = cuenta("otro-" + i, Rol.BARBERO);
            miembro(usuario, otro, RolNegocio.BARBERO);
            enNegocio(() -> barberos.saveAndFlush(new Barbero(usuario, "Cortes", reloj.instant())));
        }
        negocio = principal;
        prepararActivos(5);
        for (int i = 0; i < 2; i++) {
            var usuario = cuenta("inactivo-" + i, Rol.BARBERO);
            miembro(usuario, principal, RolNegocio.BARBERO);
            enNegocio(() -> {
                var barbero = new Barbero(usuario, "Cortes", reloj.instant());
                barbero.desactivar(reloj.instant());
                return barberos.saveAndFlush(barbero);
            });
        }
        var respuesta = operar(operacion);
        assertThat(respuesta.statusCode()).isEqualTo(operacion.equals("PAGO") ? 201 : 200);
        assertThat(jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, principal))
                .isEqualTo("PLUS");
        assertThat(jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, otro))
                .isEqualTo("PRO");
        assertThat(activos()).isEqualTo(5);
    }

    @RepeatedTest(10)
    void altaConcurrenteConReduccion_soloUnaProspera_yElPlanFinalRespetaCupo() throws Exception {
        prepararActivos(5);
        var nueva = cuenta("alta", Rol.BARBERO);
        miembro(nueva, negocio, RolNegocio.BARBERO);
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var alta = hilos.submit(() -> competir(barrera, () -> enNegocio(() ->
                    profesionales.crear(new CrearBarberoDto(nueva.getId(), null, null, null, "Cortes", null)))));
            var plan = hilos.submit(() -> competir(barrera, () -> suscripciones.cambiarPlan(negocio, Plan.PLUS,
                    new UsuarioAutenticado(plataforma.getId(), null, Optional.empty(), false,
                            plataforma.getRolPlataforma(), Optional.empty()))));
            assertThat(List.of(alta.get(20, TimeUnit.SECONDS), plan.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("OK", "LIMITE_BARBEROS_ACTIVOS");
        }
        String planFinal = jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, negocio);
        assertThat(activos()).isEqualTo(planFinal.equals("PLUS") ? 5 : 6);
        assertThat(activos()).isLessThanOrEqualTo(Plan.valueOf(planFinal).limiteBarberos());
    }

    private java.net.http.HttpResponse<String> operar(String operacion) throws Exception {
        String ruta = "/api/plataforma/negocios/" + negocio + "/suscripcion";
        return switch (operacion) {
            case "PLAN" -> http(sesiones.getFirst(), "PATCH", ruta, "{\"plan\":\"PLUS\"}");
            case "PAGO" -> http(sesiones.getFirst(), "POST", ruta + "/pagos",
                    "{\"plan\":\"PLUS\",\"meses\":1,\"medio\":\"YAPE\",\"referencia\":\"CUPO-TEST\"}");
            default -> http(sesiones.getFirst(), "POST", ruta + "/prueba", null);
        };
    }

    private void prepararActivos(int cantidad) {
        Usuario propietario = cuenta("propietario", Rol.ADMIN);
        miembro(propietario, negocio, RolNegocio.PROPIETARIO);
        for (int i = 0; i < cantidad; i++) {
            var usuario = cuenta("barbero-" + i, Rol.BARBERO);
            miembro(usuario, negocio, RolNegocio.BARBERO);
            enNegocio(() -> barberos.saveAndFlush(new Barbero(usuario, "Cortes", reloj.instant())));
        }
    }

    private long activos() { return enNegocio(() -> barberos.countByActivoTrue(negocio)); }

    private <T> T enNegocio(Supplier<T> accion) {
        return ejecutor.ejecutar(negocio, () -> new TransactionTemplate(gestor).execute(tx -> accion.get()));
    }

    private String competir(CyclicBarrier barrera, Supplier<?> accion) throws Exception {
        barrera.await(10, TimeUnit.SECONDS);
        try {
            accion.get();
            return "OK";
        } catch (NegocioException e) {
            return e.codigo().name();
        }
    }
}
