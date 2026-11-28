package pe.barberturno.common.tenancy;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import pe.barberturno.customers.Cliente;
import pe.barberturno.customers.ClienteRepository;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.scheduling.BarberoRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reproduce P3 mediante HTTP real y comprueba que el alta en B
 * conserva las pertenencias y los datos de A, verificando el aislamiento
 * entre ambas barberías para clientes, encargados y barberos con perfil profesional,
 * así como el rechazo del alta ante fichas inactivas previas.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class SegundaBarberiaIT extends PlataformaPruebaBase {
    private static final String REGISTRO = """
            {
              "nombre": "Persona ficticia",
              "correo": "segunda@ejemplo.test",
              "telefono": "999000001",
              "password": "ClaveFicticia123",
              "aceptaPrivacidad": true
            }
            """;

    @Autowired
    private BarberoRepository barberos;

    @Autowired
    private ClienteRepository clientes;

    /**
     * Escenarios de vinculación previa de la cuenta en el negocio A.
     */
    enum Escenario {
        /** Cuenta que actúa exclusivamente como cliente en A. */
        CLIENTE_A,
        /** Personal de A con membresía ENCARGADO, sin perfil profesional. */
        ENCARGADO_A,
        /** Personal de A con membresía BARBERO y perfil profesional propio vinculado. */
        BARBERO_A
    }

    /**
     * Comprueba que una cuenta existente en A (como cliente, encargado o barbero con perfil)
     * solo puede reservar en B tras el alta explícita, sin heredar permisos, sin mezclar
     * agendas ni reservas propias y conservando intactos sus datos y membresías en A.
     *
     * @param escenario vínculo previo de la cuenta en el negocio A
     * @throws Exception si ocurre algún error en las peticiones HTTP o la serialización JSON
     */
    @ParameterizedTest(name = "escenario={0}")
    @EnumSource(Escenario.class)
    void cuentaDeA_reservaEnBSoloTrasAlta_sinMezclarDatosNiRoles(
            Escenario escenario) throws Exception {

        // El reloj heredado parte de 2026-09-28.
        // Estos escenarios tienen jornada el jueves 01/10, de 09:00 a 18:00,
        // una reserva a las 10:00 y un bloqueo a las 17:00.
        var datosA = en("a", () -> DatosNegocioPrueba.crear(jdbc, "segunda-a"));
        var datosB = en("b", () -> DatosNegocioPrueba.crear(jdbc, "segunda-b"));
        var persona = cuenta("segunda");

        Long perfilBarberoAId = null;
        if (escenario == Escenario.ENCARGADO_A) {
            // Personal de A sin perfil profesional: el trigger impide reasignar barbero.usuario_id.
            membresias.save(new Membresia(
                    a, persona.getId(), RolNegocio.ENCARGADO, reloj.instant()));
        } else if (escenario == Escenario.BARBERO_A) {
            // Personal de A con perfil profesional vinculado a la cuenta desde su creación (V2-DA-39, V110).
            membresias.save(new Membresia(
                    a, persona.getId(), RolNegocio.BARBERO, reloj.instant()));
            var perfilA = en("a", () -> {
                var barbero = barberos.saveAndFlush(
                        new Barbero(persona, "Cortes clásicos", reloj.instant()));
                jdbc.update("INSERT INTO jornada (barbero_id, dia_semana, hora_inicio, hora_fin) VALUES (?, 4, '09:00', '18:00')",
                        barbero.getId());
                return barbero;
            });
            perfilBarberoAId = perfilA.getId();
        }

        var sesion = login("segunda");
        long reservaVisibleA;
        if (escenario == Escenario.ENCARGADO_A) {
            // La reserva del escenario queda asignada a este profesional (ADMIN ve todas).
            reservaVisibleA = datosA.reserva();
        } else if (escenario == Escenario.BARBERO_A) {
            // Reserva asignada específicamente a este barbero en A para verificar su agenda y detalle.
            long barberoId = perfilBarberoAId;
            reservaVisibleA = en("a", () -> DatosNegocioPrueba.reservar(
                    jdbc, datosA.ficha(), datosA.admin(), barberoId, datosA.servicio(), "CONFIRMADA", 60));
        } else {
            idCreado(http(sesion, "POST", "/api/n/a/clientes/alta",
                    null, token(sesion)));
            reservaVisibleA = idCreado(http(sesion, "POST", "/api/n/a/reservas",
                    solicitud(datosA), token(sesion)));
        }

        var respuestaA = leer(sesion, "/api/n/a/sesion");
        var identidadA = mapper.readTree(respuestaA.body());
        if (escenario == Escenario.BARBERO_A) {
            assertThat(identidadA.get("rol").asString()).isEqualTo("BARBERO");
            assertThat(identidadA.get("rolNegocio").asString()).isEqualTo("BARBERO");
            assertThat(identidadA.get("barberoId").asLong()).isEqualTo(perfilBarberoAId);

            // Ve su agenda de A con la reserva asignada
            var agendaA = mapper.readTree(leer(sesion,
                    "/api/n/a/reservas?desde=2026-10-01&hasta=2026-10-01").body());
            assertThat(agendaA.get("totalElementos").asLong()).isGreaterThanOrEqualTo(1);
            var idsAgendaA = new ArrayList<Long>();
            for (var item : agendaA.get("contenido")) {
                idsAgendaA.add(item.get("id").asLong());
            }
            assertThat(idsAgendaA).contains(reservaVisibleA);
        } else if (escenario == Escenario.ENCARGADO_A) {
            assertThat(identidadA.get("rol").asString()).isNotEqualTo("CLIENTE").isNotBlank();
            assertThat(identidadA.get("rolNegocio").asString()).isEqualTo("ENCARGADO");
            assertThat(identidadA.get("barberoId").isNull()).isTrue();
        } else {
            assertThat(identidadA.get("rol").asString()).isEqualTo("CLIENTE");
            assertThat(identidadA.get("rolNegocio").isNull()).isTrue();
            assertThat(identidadA.get("barberoId").isNull()).isTrue();
        }

        leer(sesion, "/api/n/a/reservas/" + reservaVisibleA);
        var antesA = huella("a");

        var identidadB = mapper.readTree(leer(sesion, "/api/n/b/sesion").body());
        assertThat(identidadB.get("rol").isNull()).isTrue();
        assertThat(identidadB.get("rolNegocio").isNull()).isTrue();
        assertThat(identidadB.get("barberoId").isNull()).isTrue();

        // Sin acceso a la agenda de B antes del alta (RolNegocioFilter rechaza sin rol local con 403)
        codigo(http(sesion, "GET",
                "/api/n/b/reservas?desde=2026-10-01&hasta=2026-10-01", null, null),
                403, "PROHIBIDO");
        codigo(http(sesion, "GET", "/api/n/b/agenda", null, null), 403, "PROHIBIDO");

        // Pedir papel CLIENTE tampoco inventa una ficha ni eleva permisos.
        var reducida = sesionComoCliente(sesion, "b");
        assertThat(reducida.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(reducida.body()).get("rol").isNull()).isTrue();

        codigo(http(sesion, "POST", "/api/n/b/reservas",
                solicitud(datosB), token(sesion)), 403, "PROHIBIDO");

        // Sesión válida: ninguna de estas escrituras elude CSRF.
        for (String csrf : new String[]{null, "incorrecto"}) {
            codigo(http(sesion, "POST", "/api/n/b/reservas",
                    solicitud(datosB), csrf), 403, "PROHIBIDO");
            codigo(http(sesion, "POST", "/api/n/b/clientes/alta",
                    null, csrf), 403, "PROHIBIDO");
            codigo(http(sesion, "POST", "/api/n/b/registro",
                    REGISTRO, csrf), 403, "PROHIBIDO");
        }

        var visitante = anonima();
        codigo(http(visitante, "GET", "/api/auth/sesion", null, null),
                401, "NO_AUTENTICADO");
        codigo(http(visitante, "POST", "/api/n/b/clientes/alta",
                null, token(visitante)), 401, "NO_AUTENTICADO");
        codigo(http(visitante, "POST", "/api/n/b/registro",
                REGISTRO, token(visitante)), 409, "CORREO_DUPLICADO");

        String rolEsperadoA = switch (escenario) {
            case CLIENTE_A -> "CLIENTE";
            case ENCARGADO_A -> "ENCARGADO";
            case BARBERO_A -> "BARBERO";
        };

        var relacionesAntes = mapper.readTree(
                leer(sesion, "/api/mis-negocios").body());
        assertThat(relacionesAntes.size()).isEqualTo(1);
        assertThat(relacionesAntes.get(0).get("slug").asString()).isEqualTo("a");
        assertThat(relacionesAntes.get(0).get("rol").asString()).isEqualTo(rolEsperadoA);

        long fichaB = idCreado(http(sesion, "POST", "/api/n/b/clientes/alta",
                null, token(sesion)));
        assertThat(fichaB).isPositive();

        var despuesAlta = mapper.readTree(leer(sesion, "/api/n/b/sesion").body());
        assertThat(despuesAlta.get("rol").asString()).isEqualTo("CLIENTE");
        assertThat(despuesAlta.get("rolNegocio").isNull()).isTrue();
        assertThat(despuesAlta.get("barberoId").isNull()).isTrue();

        // Sin acceso a la agenda de B tampoco tras el alta (SecurityConfig exige BARBERO o ADMIN)
        codigo(http(sesion, "GET",
                "/api/n/b/reservas?desde=2026-10-01&hasta=2026-10-01", null, null),
                403, "PROHIBIDO");
        codigo(http(sesion, "GET", "/api/n/b/agenda", null, null), 403, "PROHIBIDO");

        reducida = sesionComoCliente(sesion, "b");
        assertThat(reducida.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(reducida.body()).get("rol").asString())
                .isEqualTo("CLIENTE");

        long reservaB = idCreado(http(sesion, "POST", "/api/n/b/reservas",
                solicitud(datosB), token(sesion)));
        leer(sesion, "/api/n/b/reservas/" + reservaB);

        // Tras reservar en B como cliente, su agenda de A no muestra esa reserva y su papel en A no cambia
        if (escenario == Escenario.BARBERO_A) {
            var agendaADespues = mapper.readTree(leer(sesion,
                    "/api/n/a/reservas?desde=2026-10-01&hasta=2026-10-01").body());
            var idsAgendaADespues = new ArrayList<Long>();
            for (var item : agendaADespues.get("contenido")) {
                idsAgendaADespues.add(item.get("id").asLong());
            }
            assertThat(idsAgendaADespues).contains(reservaVisibleA).doesNotContain(reservaB);
        }

        // El alta no convierte el registro público en una vinculación.
        codigo(http(visitante, "POST", "/api/n/b/registro",
                REGISTRO, token(visitante)), 409, "CORREO_DUPLICADO");

        // Repetir el alta conserva el contrato actual: conflicto.
        codigo(http(sesion, "POST", "/api/n/b/clientes/alta",
                null, token(sesion)), 409, "CONFLICTO");

        // A era visible para este actor; cambiar la ruta a B debe ocultarla.
        codigo(http(sesion, "GET",
                "/api/n/b/reservas/" + reservaVisibleA, null, null),
                404, "NO_ENCONTRADO");
        codigo(http(sesion, "GET",
                "/api/n/a/reservas/" + reservaB, null, null),
                404, "NO_ENCONTRADO");

        // En B tampoco puede consultar la reserva de otro cliente.
        codigo(http(sesion, "GET",
                "/api/n/b/reservas/" + datosB.reserva(), null, null),
                404, "NO_ENCONTRADO");
        codigo(http(sesion, "GET", "/api/n/b/equipo", null, null),
                403, "PROHIBIDO");

        // Aislamiento adicional: listado de clientes (personal) en B denegado
        codigo(http(sesion, "GET", "/api/n/b/clientes", null, null),
                403, "PROHIBIDO");

        // Reservas propias de B no incluyen las de A
        var propiasB = mapper.readTree(
                leer(sesion, "/api/n/b/reservas/mias").body());
        assertThat(propiasB.get("totalElementos").asLong()).isEqualTo(1);
        assertThat(propiasB.get("contenido").size()).isEqualTo(1);
        assertThat(propiasB.get("contenido").get(0).get("id").asLong())
                .isEqualTo(reservaB);
        var idsPropiasB = new ArrayList<Long>();
        for (var item : propiasB.get("contenido")) {
            idsPropiasB.add(item.get("id").asLong());
        }
        assertThat(idsPropiasB).contains(reservaB).doesNotContain(reservaVisibleA);

        // Y viceversa: reservas propias de A no incluyen las de B
        if (escenario == Escenario.CLIENTE_A) {
            var propiasA = mapper.readTree(
                    leer(sesion, "/api/n/a/reservas/mias").body());
            var idsPropiasA = new ArrayList<Long>();
            for (var item : propiasA.get("contenido")) {
                idsPropiasA.add(item.get("id").asLong());
            }
            assertThat(idsPropiasA).contains(reservaVisibleA).doesNotContain(reservaB);
        } else {
            // ENCARGADO y BARBERO no tienen ficha cliente en A: /reservas/mias deniega 403
            codigo(http(sesion, "GET", "/api/n/a/reservas/mias", null, null),
                    403, "PROHIBIDO");
        }

        // mis-negocios lista A con su relación y B como CLIENTE, sin duplicados
        var relaciones = mapper.readTree(
                leer(sesion, "/api/mis-negocios").body());
        assertThat(relaciones.size()).isEqualTo(2);
        var slugs = new ArrayList<String>();
        for (var fila : relaciones) {
            String slug = fila.get("slug").asString();
            slugs.add(slug);
            assertThat(fila.get("rol").asString()).isEqualTo(
                    slug.equals("a") ? rolEsperadoA : "CLIENTE");
        }
        assertThat(slugs).containsExactlyInAnyOrder("a", "b");

        // Ninguna membresía nueva en B (verificación JPA y consulta SQL directa)
        assertThat(membresias.findByNegocioIdAndUsuarioId(b, persona.getId()))
                .isEmpty();
        long membresiasPersonaEnB = jdbc.queryForObject(
                "select count(*) from membresia where negocio_id = ? and usuario_id = ?",
                Long.class, b, persona.getId());
        assertThat(membresiasPersonaEnB).isZero();

        // El papel e identidad en A permanecen idénticos
        assertThat(mapper.readTree(leer(sesion, "/api/n/a/sesion").body()))
                .isEqualTo(identidadA);
        leer(sesion, "/api/n/a/reservas/" + reservaVisibleA);
        assertThat(huella("a")).isEqualTo(antesA);
    }

    /**
     * Comprueba que una ficha inactiva previa en B impide el alta propia (409 CONFLICTO),
     * no se reactiva, conserva rol nulo en sesión y no permite realizar reservas (403 PROHIBIDO).
     *
     * @throws Exception si ocurre algún error en las peticiones HTTP o la serialización JSON
     */
    @Test
    void altaEnB_conFichaInactivaPrevia_rechazaConConflictoSinReactivarNiDarAcceso()
            throws Exception {
        var datosA = en("a", () -> DatosNegocioPrueba.crear(jdbc, "inactiva-a"));
        var datosB = en("b", () -> DatosNegocioPrueba.crear(jdbc, "inactiva-b"));
        var persona = cuenta("segunda-inactiva");

        // Ficha en B creada y desactivada mediante el método de dominio (Cliente.desactivar)
        en("b", () -> {
            var ficha = clientes.saveAndFlush(new Cliente(persona, reloj.instant()));
            ficha.desactivar(reloj.instant());
            return clientes.saveAndFlush(ficha);
        });

        assertThat(en("b", () -> jdbc.queryForObject(
                "select activo from cliente where usuario_id = ?",
                Boolean.class, persona.getId()))).isFalse();

        var sesion = login("segunda-inactiva");

        // POST /api/n/b/clientes/alta -> 409 CONFLICTO (ClienteAltaService detecta ficha existente)
        codigo(http(sesion, "POST", "/api/n/b/clientes/alta",
                null, token(sesion)), 409, "CONFLICTO");

        // GET /api/n/b/sesion sigue con rol, rolNegocio y barberoId nulos
        var sesionB = mapper.readTree(leer(sesion, "/api/n/b/sesion").body());
        assertThat(sesionB.get("rol").isNull()).isTrue();
        assertThat(sesionB.get("rolNegocio").isNull()).isTrue();
        assertThat(sesionB.get("barberoId").isNull()).isTrue();

        // Intento de reserva en B sigue en 403 PROHIBIDO
        codigo(http(sesion, "POST", "/api/n/b/reservas",
                solicitud(datosB), token(sesion)), 403, "PROHIBIDO");

        // La ficha sigue inactiva (no se reactivó tras el alta rechazada)
        boolean sigueInactivaSql = en("b", () -> jdbc.queryForObject(
                "select activo from cliente where usuario_id = ?",
                Boolean.class, persona.getId()));
        assertThat(sigueInactivaSql).isFalse();
        assertThat(en("b", () -> clientes.findByNegocioIdAndUsuarioId(b, persona.getId()))
                .orElseThrow().isActivo()).isFalse();

        // Tampoco se crea membresía en B
        long membresiasPersonaEnB = jdbc.queryForObject(
                "select count(*) from membresia where negocio_id = ? and usuario_id = ?",
                Long.class, b, persona.getId());
        assertThat(membresiasPersonaEnB).isZero();
    }

    /**
     * Construye el cuerpo JSON para crear una reserva en el horario de prueba.
     *
     * @param datos escenario del negocio con servicio y barbero creados
     * @return representación JSON de la solicitud de reserva
     */
    private String solicitud(DatosNegocioPrueba datos) {
        return """
                {
                  "servicioId": %d,
                  "barberoId": %d,
                  "inicio": "2026-10-01T11:00:00-05:00"
                }
                """.formatted(datos.servicio(), datos.barbero());
    }

    /**
     * Realiza una petición GET autenticada y exige estado 200 OK.
     *
     * @param sesion sesión autenticada con cookies
     * @param ruta ruta HTTP absoluta en el servidor
     * @return respuesta recibida
     * @throws Exception si falla la transmisión HTTP
     */
    private HttpResponse<String> leer(Sesion sesion, String ruta)
            throws Exception {
        var respuesta = http(sesion, "GET", ruta, null, null);
        assertThat(respuesta.statusCode()).as(respuesta.body()).isEqualTo(200);
        return respuesta;
    }

    /**
     * Exige estado 201 Created y extrae el identificador del cuerpo JSON.
     *
     * @param respuesta respuesta HTTP resultante
     * @return identificador numérico creado
     * @throws Exception si falla la lectura del JSON o el estado no es 201
     */
    private long idCreado(HttpResponse<String> respuesta) throws Exception {
        assertThat(respuesta.statusCode()).as(respuesta.body()).isEqualTo(201);
        return mapper.readTree(respuesta.body()).get("id").asLong();
    }

    /**
     * Valida el código de estado HTTP y el código de error en la respuesta JSON.
     *
     * @param respuesta respuesta HTTP recibida
     * @param estado código de estado HTTP esperado
     * @param codigo código de error de negocio esperado (RFC 9457)
     * @throws Exception si falla la lectura del cuerpo JSON
     */
    private void codigo(HttpResponse<String> respuesta, int estado, String codigo)
            throws Exception {
        assertThat(respuesta.statusCode()).as(respuesta.body()).isEqualTo(estado);
        assertThat(mapper.readTree(respuesta.body()).get("codigo").asString())
                .isEqualTo(codigo);
    }

    /**
     * Solicita la sesión explícita con cabecera X-BT-Papel: CLIENTE.
     *
     * @param sesion sesión autenticada con cookies
     * @param slug identificador del negocio en la ruta
     * @return respuesta recibida del servidor
     * @throws Exception si falla la transmisión HTTP
     */
    private HttpResponse<String> sesionComoCliente(Sesion sesion, String slug)
            throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create(
                "http://127.0.0.1:" + puerto + "/api/n/" + slug + "/sesion"))
                .header("X-BT-Papel", "CLIENTE")
                .GET()
                .build();
        return sesion.cliente().send(
                peticion, HttpResponse.BodyHandlers.ofString());
    }
}
