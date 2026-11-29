package pe.barberturno.reservations;

import static org.assertj.core.api.Assertions.assertThat;
import static pe.barberturno.support.RutasNegocioPruebas.negocio;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.annotation.DirtiesContext;
import pe.barberturno.catalog.Servicio;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.customers.Cliente;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.support.DatosPrueba;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

/** Pruebas HTTP de búsqueda de citas y límites de autorización V2-DA-135/138. */
@SpringBootTest(properties = {
        "barberturno.admin.correo=", "barberturno.admin.password=", "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=pe.barberturno.support.SqlPruebas"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ReservaBusquedaIT extends ReservaPruebaBase {
    @Autowired private Environment entorno;
    @Autowired private EjecutorEnNegocio ejecutor;
    private Usuario admin;

    @BeforeEach
    void prepararAdmin() {
        admin = DatosPrueba.guardarPersonalV1(usuarios, membresias, clientes,
                new Usuario("Administradora ficticia", "admin-busqueda@ejemplo.test", null,
                        "hash-ficticio-no-utilizable", Rol.ADMIN, null, reloj.instant()));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder lista(Usuario actor) {
        return get(negocio("/api/reservas")).cookie(sesion(actor))
                .param("desde", "2026-10-01").param("hasta", "2026-10-01");
    }

    private Reserva crear(Usuario propietario, String nombre, String telefono, String hora, EstadoReserva estado) {
        var ficha = clientes.findByUsuarioId(propietario.getId()).orElseThrow();
        ficha.actualizarDatos(nombre, telefono, reloj.instant());
        clientes.saveAndFlush(ficha);
        var inicio = TiempoNegocio.inicioDelDia(LocalDate.of(2026, 10, 1))
                .plusSeconds(LocalTime.parse(hora).toSecondOfDay());
        return reservas.saveAndFlush(new Reserva(ficha, barbero, servicio, inicio, estado, propietario, reloj.instant()));
    }

    @Test
    void buscar_nombreTelefonoCodigo_yCombinaEstadoYBarbero() throws Exception {
        var reserva = crear(cliente, "Ana Demo", "999123456", "10:00", EstadoReserva.CONFIRMADA);
        mvc.perform(lista(admin).param("q", "ana demo"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(lista(admin).param("q", "999123"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(reserva.getId()));
        mvc.perform(lista(admin).param("q", "bt-" + reserva.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(reserva.getId()));
        mvc.perform(lista(admin).param("q", "ana").param("estado", "CONFIRMADA")
                .param("barberoId", barbero.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(lista(admin).param("q", "ana").param("estado", "PENDIENTE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void buscar_escapaPorcentajeYGuionBajoComoTextoLiteral() throws Exception {
        var literal = crear(cliente, "Cliente 100% Ficha_literal", "999123456", "10:00", EstadoReserva.PENDIENTE);
        var comodin = datos.cliente("comodin");
        crear(comodin, "Cliente 100X FichaXliteral", "999123457", "10:30", EstadoReserva.PENDIENTE);
        mvc.perform(lista(admin).param("q", "100%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(literal.getId()));
        mvc.perform(lista(admin).param("q", "Ficha_"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(literal.getId()));
    }

    @Test
    void busquedaCortaOLargaDa400_yBusquedaEnBlancoSeOmite() throws Exception {
        crear(cliente, "Ana Demo", "999123456", "10:00", EstadoReserva.PENDIENTE);
        mvc.perform(lista(admin).param("q", "a"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        mvc.perform(lista(admin).param("q", "x".repeat(61)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        mvc.perform(lista(admin).param("q", "  "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1));
    }

    @Test
    void busquedaYFichaSonSoloParaAdmin_yFichaLimitaAlNegocioActual() throws Exception {
        var reserva = crear(cliente, "Ana Demo", "999123456", "10:00", EstadoReserva.PENDIENTE);
        mvc.perform(lista(barbero.getUsuario()).param("q", "Ana"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        mvc.perform(lista(cliente).param("q", "Ana"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        mvc.perform(lista(barbero.getUsuario()).param("fichaId", clientes.findByUsuarioId(cliente.getId())
                        .orElseThrow().getId().toString()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        mvc.perform(lista(admin).param("fichaId", clientes.findByUsuarioId(cliente.getId())
                        .orElseThrow().getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(reserva.getId()));
        mvc.perform(lista(admin).param("fichaId", "999999999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        mvc.perform(lista(admin).param("fichaId", "0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        mvc.perform(lista(admin).param("fichaId", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
    }

    @Test
    void fichaDeOtroNegocio_noFiltraCitasNiApareceEnBusqueda() throws Exception {
        long negocioB = crearNegocioB();
        long[] fichaYReserva = ejecutor.ejecutar(negocioB, () -> {
            var clienteB = usuarios.saveAndFlush(new Usuario("Cliente Segunda Barbería",
                    "cliente-busqueda@ejemplo.test", "999123457", "hash-ficticio-no-utilizable",
                    Rol.CLIENTE, reloj.instant(), reloj.instant()));
            var fichaB = clientes.saveAndFlush(new Cliente(clienteB, reloj.instant()));
            var propietarioB = usuarios.saveAndFlush(new Usuario("Propietario Segunda Barbería",
                    "admin-busqueda-b@ejemplo.test", null, "hash-ficticio-no-utilizable",
                    Rol.ADMIN, null, reloj.instant()));
            membresias.save(new Membresia(negocioB, propietarioB.getId(), RolNegocio.BARBERO, reloj.instant()));
            var barberoB = barberos.saveAndFlush(new Barbero(propietarioB, "Corte", reloj.instant()));
            var servicioB = servicios.saveAndFlush(new Servicio(
                    "Corte segunda barbería", "Servicio ficticio", (short) 30, new BigDecimal("20.00"), reloj.instant()));
            var inicioB = TiempoNegocio.inicioDelDia(LocalDate.of(2026, 10, 1)).plusSeconds(10 * 3600);
            var reservaB = reservas.saveAndFlush(new Reserva(
                    fichaB, barberoB, servicioB, inicioB, EstadoReserva.PENDIENTE, propietarioB, reloj.instant()));
            return new long[] { fichaB.getId(), reservaB.getId() };
        });

        assertThat(fichaYReserva[0]).isPositive();
        assertThat(fichaYReserva[1]).isPositive();
        mvc.perform(lista(admin).param("fichaId", Long.toString(fichaYReserva[0])))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0))
                .andExpect(jsonPath("$.contenido").isEmpty());
        mvc.perform(lista(admin).param("q", "Cliente Segunda Barbería"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0))
                .andExpect(jsonPath("$.contenido").isEmpty());
    }

    private long crearNegocioB() throws Exception {
        try (var conexion = DriverManager.getConnection(
                entorno.getRequiredProperty("spring.datasource.url"),
                entorno.getRequiredProperty("spring.flyway.user"),
                entorno.getRequiredProperty("spring.flyway.password"));
                var sentencia = conexion.prepareStatement("""
                        INSERT INTO negocio (slug, nombre, creado_en, actualizado_en)
                        VALUES ('negocio-b', 'Barbería B ficticia', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        RETURNING id
                        """)) {
            if (!"barberturno_v2_test".equals(conexion.getCatalog())) {
                throw new IllegalStateException("La preparación requiere la base v2 de pruebas.");
            }
            try (var resultado = sentencia.executeQuery()) {
                resultado.next();
                long id = resultado.getLong(1);
                try (var suscripcion = conexion.prepareStatement("""
                        INSERT INTO suscripcion (negocio_id,plan,modalidad,creada_en,actualizada_en)
                        VALUES (?,'PRO','PILOTO',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                        """)) {
                    suscripcion.setLong(1, id);
                    suscripcion.executeUpdate();
                }
                return id;
            }
        }
    }
}
