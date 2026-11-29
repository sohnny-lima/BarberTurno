package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.Timestamp;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pe.barberturno.catalog.Servicio;
import pe.barberturno.catalog.ServicioRepository;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.customers.Cliente;
import pe.barberturno.billing.dto.RegistrarPagoDto;
import pe.barberturno.customers.ClienteRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.scheduling.Jornada;
import pe.barberturno.scheduling.JornadaRepository;
import pe.barberturno.scheduling.BarberoService;
import pe.barberturno.scheduling.dto.CrearBarberoDto;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.whatsapp.CanalWhatsAppService;
import pe.barberturno.whatsapp.dto.RegistrarCanalWhatsAppDto;

/** Integración de los límites operativos por vencimiento y de plan en el servidor. */
@AutoConfigureMockMvc
class SuscripcionVencidaIT extends SuscripcionPruebaBase {
    @Autowired MockMvc mvc;
    @Autowired ClienteRepository clientes;
    @Autowired BarberoRepository barberos;
    @Autowired ServicioRepository servicios;
    @Autowired JornadaRepository jornadas;
    @Autowired EjecutorEnNegocio ejecutor;
    @Autowired BarberoService servicioBarberos;
    @Autowired CanalWhatsAppService canales;

    @Test
    void vencida_bloqueaEscriturasMantieneLecturasYPermiteCancelacionYSalida() throws Exception {
        Usuario propietario = cuenta("propietario-vencida", Rol.ADMIN);
        miembro(propietario, negocio, RolNegocio.PROPIETARIO);
        Usuario encargado = cuenta("encargado-vencida", Rol.ADMIN);
        miembro(encargado, negocio, RolNegocio.ENCARGADO);
        Usuario cliente = cuenta("cliente-vencida", Rol.CLIENTE);
        var recursos = prepararReserva(cliente);
        var ownerHttp = sesion(propietario);
        var clienteHttp = sesion(cliente);
        var encargadoHttp = sesion(encargado);
        var reserva = http(clienteHttp, "POST", "/api/n/barberturno/reservas",
                """
                        {"servicioId":%d,"barberoId":%d,"inicio":"2026-10-01T10:00:00-05:00"}
                        """.formatted(recursos.servicioId(), recursos.barberoId()), "CLIENTE");
        assertThat(reserva.statusCode()).isEqualTo(201);
        long reservaId = mapper.readTree(reserva.body()).get("id").asLong();

        vencer(negocio);
        assertThat(http(ownerHttp, "POST", "/api/n/barberturno/barberos", "{}").statusCode()).isEqualTo(409);
        var bloqueada = http(clienteHttp, "POST", "/api/n/barberturno/reservas",
                """
                        {"servicioId":%d,"barberoId":%d,"inicio":"2026-10-01T11:00:00-05:00"}
                        """.formatted(recursos.servicioId(), recursos.barberoId()), "CLIENTE");
        assertThat(bloqueada.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(bloqueada.body()).get("codigo").asString()).isEqualTo("SUSCRIPCION_VENCIDA");

        assertThat(http(ownerHttp, "GET", "/api/n/barberturno/reservas?desde=2026-10-01&hasta=2026-10-02", null)
                .statusCode()).isEqualTo(200);
        assertThat(http(clienteHttp, "GET", "/api/n/barberturno/reservas/mias", null, "CLIENTE").statusCode())
                .isEqualTo(200);
        assertThat(http(ownerHttp, "GET", "/api/n/barberturno/clientes", null).statusCode()).isEqualTo(200);
        assertThat(http(ownerHttp, "GET", "/api/n/barberturno/reportes/resumen?desde=2026-10-01&hasta=2026-10-02",
                null).statusCode()).isEqualTo(200);
        assertThat(http(ownerHttp, "GET",
                "/api/n/barberturno/reportes/resumen.xlsx?desde=2026-10-01&hasta=2026-10-02", null)
                .statusCode()).isEqualTo(200);

        var cancelacion = mvc.perform(csrf(post("/api/n/barberturno/reservas/" + reservaId + "/cancelacion"),
                clienteHttp).header("X-BT-Papel", "CLIENTE").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0}"));
        cancelacion.andExpect(status().isOk());
        mvc.perform(csrf(post("/api/n/barberturno/equipo/salida"), encargadoHttp)).andExpect(status().isOk());

        var actor = new UsuarioAutenticado(plataforma.getId(), null, Optional.empty(), false,
                RolPlataforma.ADMIN_PLATAFORMA, Optional.empty());
        suscripciones.registrarPago(negocio, new RegistrarPagoDto(Plan.PLUS, 1, "YAPE", "PAGO-TEST"), actor);
        assertThat(jdbc.queryForObject("select modalidad from suscripcion where negocio_id=?", String.class, negocio))
                .isEqualTo("PAGADA");
        var trasPago = http(ownerHttp, "POST", "/api/n/barberturno/barberos", "{}");
        assertThat(trasPago.statusCode()).isEqualTo(400);
    }

    @Test
    void planPlus_limitaCincoBarberos_yNoIncluyeWhatsApp() throws Exception {
        try (var conexion = DriverManager.getConnection(
                sql.entorno().getRequiredProperty("spring.datasource.url"),
                sql.entorno().getRequiredProperty("spring.flyway.user"),
                sql.entorno().getRequiredProperty("spring.flyway.password"));
             var sentencia = conexion.prepareStatement(
                     "update negocio set limite_barberos_activos=10 where id=?")) {
            if (!"barberturno_v2_test".equals(conexion.getCatalog())) {
                throw new IllegalStateException("El cupo se configura solo en la base de pruebas.");
            }
            sentencia.setLong(1, negocio);
            assertThat(sentencia.executeUpdate()).isEqualTo(1);
        }
        jdbc.update("update suscripcion set plan='PLUS' where negocio_id=?", negocio);
        for (int i = 0; i < 5; i++) {
            Usuario usuario = cuenta("cupo-" + i, Rol.BARBERO);
            miembro(usuario, negocio, RolNegocio.BARBERO);
            ejecutor.ejecutar("barberturno", () -> servicioBarberos.crear(
                    new CrearBarberoDto(usuario.getId(), null, null, null, "Cortes", null)));
        }
        Usuario sexto = cuenta("cupo-sexto", Rol.BARBERO);
        miembro(sexto, negocio, RolNegocio.BARBERO);
        assertThatThrownBy(() -> ejecutor.ejecutar("barberturno", () -> servicioBarberos.crear(
                new CrearBarberoDto(sexto.getId(), null, null, null, "Cortes", null))))
                .isInstanceOfSatisfying(pe.barberturno.common.error.NegocioException.class,
                        error -> assertThat(error.codigo()).isEqualTo(ErrorCodigo.LIMITE_BARBEROS_ACTIVOS));

        assertThatThrownBy(() -> canales.registrar(negocio,
                new RegistrarCanalWhatsAppDto("1234", "5678", "+51999000001"),
                new UsuarioAutenticado(plataforma.getId(), null, Optional.empty(), false,
                        RolPlataforma.ADMIN_PLATAFORMA, Optional.empty())))
                .isInstanceOfSatisfying(pe.barberturno.common.error.NegocioException.class,
                        error -> assertThat(error.codigo()).isEqualTo(ErrorCodigo.FUNCION_NO_INCLUIDA));
    }

    private RecursosReserva prepararReserva(Usuario cliente) {
        return ejecutor.ejecutar("barberturno", () -> {
            var ficha = clientes.saveAndFlush(new Cliente(cliente, reloj.instant()));
            Usuario usuarioBarbero = cuenta("barbero-reserva", Rol.BARBERO);
            miembro(usuarioBarbero, negocio, RolNegocio.BARBERO);
            var barbero = barberos.saveAndFlush(new Barbero(usuarioBarbero, "Cortes", reloj.instant()));
            var servicio = servicios.saveAndFlush(new Servicio("Corte de prueba", "Descripción ficticia",
                    (short) 30, new BigDecimal("20.00"), reloj.instant()));
            for (short dia = 1; dia <= 7; dia++) {
                jornadas.saveAndFlush(new Jornada(barbero, dia, LocalTime.of(9, 0), LocalTime.of(18, 0)));
            }
            return new RecursosReserva(ficha.getId(), barbero.getId(), servicio.getId());
        });
    }

    private void vencer(long negocioId) {
        var ahora = reloj.instant();
        jdbc.update("""
                update suscripcion set modalidad='PRUEBA', plan='PLUS', prueba_inicio=?, prueba_fin=?, cancelada=false
                where negocio_id=?
                """, Timestamp.from(ahora.minusSeconds(7 * 86400L)),
                Timestamp.from(ahora.minusSeconds(1)), negocioId);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder csrf(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder solicitud, Sesion sesion)
            throws Exception {
        var cookie = new jakarta.servlet.http.Cookie("BT_SESION",
                sesion.cookies().getCookieStore().getCookies().stream()
                        .filter(value -> value.getName().equals("BT_SESION")).findFirst().orElseThrow().getValue());
        var token = new jakarta.servlet.http.Cookie("XSRF-TOKEN", csrf(sesion));
        return solicitud.cookie(cookie, token).header("X-XSRF-TOKEN", token.getValue());
    }

    private record RecursosReserva(long fichaId, long barberoId, long servicioId) { }
}
