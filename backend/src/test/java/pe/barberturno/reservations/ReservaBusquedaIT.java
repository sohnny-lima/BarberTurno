package pe.barberturno.reservations;

import static pe.barberturno.support.RutasNegocioPruebas.negocio;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import pe.barberturno.common.time.TiempoNegocio;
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
}
