package pe.barberturno.customers;

import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.auth.JwtService;
import pe.barberturno.catalog.Servicio;
import pe.barberturno.catalog.ServicioRepository;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.ContextoNegocio;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.customers.dto.ClienteResumenDto;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.MembresiaRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.reservations.EstadoReserva;
import pe.barberturno.reservations.Reserva;
import pe.barberturno.reservations.ReservaRepository;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.support.SqlPruebas;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración de listado de fichas y métricas agregadas de reservas (V2-DA-136, V2-DA-138).
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.minimum-idle=1",
        "barberturno.admin.correo=",
        "barberturno.admin.password=",
        "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=pe.barberturno.support.SqlPruebas"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ClienteListaIT {
    @Autowired private MockMvc mvc;
    @Autowired private ContextoNegocio contexto;
    @Autowired private EjecutorEnNegocio ejecutor;
    @Autowired private DirectorioNegocios directorio;
    @Autowired private PlatformTransactionManager gestor;
    @Autowired private Environment entorno;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JdbcNegocioPruebas sql;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private MembresiaRepository membresias;
    @Autowired private ClienteRepository clientes;
    @Autowired private ClienteController controlador;
    @Autowired private ServicioRepository servicios;
    @Autowired private BarberoRepository barberos;
    @Autowired private ReservaRepository reservas;
    @Autowired private JwtService jwt;
    @Autowired private RelojAjustable reloj;
    private long a;
    private long b;

    @BeforeEach
    void preparar() throws Exception {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
        try (var conexion = DriverManager.getConnection(entorno.getRequiredProperty("spring.datasource.url"),
                entorno.getRequiredProperty("spring.flyway.user"),
                entorno.getRequiredProperty("spring.flyway.password"));
                var sentencia = conexion.prepareStatement(
                        "insert into negocio(slug,nombre,creado_en,actualizado_en) values (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)")) {
            assertThat(conexion.getCatalog()).isEqualTo("barberturno_v2_test");
            for (String slug : new String[]{"a", "b"}) {
                sentencia.setString(1, slug);
                sentencia.setString(2, "Negocio ficticio " + slug);
                sentencia.executeUpdate();
            }
        }
        jdbc.update("""
                INSERT INTO suscripcion (negocio_id,plan,modalidad,creada_en,actualizada_en)
                SELECT id,'PRO','PILOTO',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP FROM negocio WHERE slug IN ('a','b')
                ON CONFLICT (negocio_id) DO NOTHING
                """);
        a = directorio.buscar("a").orElseThrow();
        b = directorio.buscar("b").orElseThrow();
        SqlPruebas.limpiar();
    }

    @AfterEach
    void limpiar() {
        assertThat(contexto.delimitado()).isFalse();
        LimpiezaBaseDatos.limpiar(sql);
        SqlPruebas.limpiar();
    }

    @Test
    void permisos_propietarioYEncargadoListan_barberoClienteSinRolYPlataformaRechazados403() throws Exception {
        var cuentaCliente = persona("cliente-a", "999000111");
        en("a", () -> clientes.saveAndFlush(new Cliente(cuentaCliente, reloj.instant())));
        var cuentaBarbero = persona("barbero-a", "999000222");
        membresias.save(new Membresia(a, cuentaBarbero.getId(), RolNegocio.BARBERO, reloj.instant()));

        mvc.perform(get("/api/n/a/clientes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/n/a/clientes").cookie(sesion(cuentaCliente))).andExpect(status().isForbidden());
        mvc.perform(get("/api/n/a/clientes").cookie(sesion(cuentaBarbero))).andExpect(status().isForbidden());
        // Con HTTP real (seguridad incluida), el propietario obtiene la lista: la regla de SecurityConfig existe.
        var cuentaPropietaria = persona("propietaria-a", "999000333");
        membresias.save(new Membresia(a, cuentaPropietaria.getId(), RolNegocio.PROPIETARIO, reloj.instant()));
        mvc.perform(get("/api/n/a/clientes").cookie(sesion(cuentaPropietaria))).andExpect(status().isOk());

        var actorBarbero = new UsuarioAutenticado(cuentaBarbero.getId(), Rol.BARBERO, Optional.empty(),
                false, RolPlataforma.NINGUNO, Optional.of(RolNegocio.BARBERO));
        var actorCliente = new UsuarioAutenticado(cuentaCliente.getId(), Rol.CLIENTE, Optional.empty(),
                false, RolPlataforma.NINGUNO, Optional.empty());
        var actorPlataforma = new UsuarioAutenticado(999L, null, Optional.empty(),
                false, RolPlataforma.ADMIN_PLATAFORMA, Optional.empty());

        for (var noAutorizado : List.of(actorBarbero, actorCliente, actorPlataforma)) {
            assertThatThrownBy(() -> en("a", () -> controlador.listar(null, true, 0, 20, noAutorizado)))
                    .isInstanceOfSatisfying(NegocioException.class,
                            e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.PROHIBIDO));
        }
        assertThatThrownBy(() -> en("a", () -> controlador.listar(null, true, 0, 20, null)))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.PROHIBIDO));

        for (var rol : List.of(RolNegocio.PROPIETARIO, RolNegocio.ENCARGADO)) {
            var gestorActor = actorGestor(rol);
            var pagina = en("a", () -> controlador.listar(null, true, 0, 20, gestorActor));
            assertThat(pagina.totalElementos()).isEqualTo(1);
            assertThat(pagina.contenido()).singleElement().satisfies(resumen -> {
                assertThat(resumen.nombre()).isEqualTo(cuentaCliente.getNombre());
                assertThat(resumen.tieneCuenta()).isTrue();
            });
        }
    }

    @Test
    void separacion_fichasDeBNoAparecenEnA_inclusoConMismoUsuarioEnAmbasBarberias() {
        var compartida = persona("compartida", "999100100");
        var soloB = persona("exclusiva-b", "999200200");

        var fichaA = en("a", () -> {
            var c = new Cliente(compartida, reloj.instant());
            c.actualizarDatos("Ana en Barbería A", "999111222", reloj.instant());
            return clientes.saveAndFlush(c);
        });
        var fichaBCompartida = en("b", () -> {
            var c = new Cliente(compartida, reloj.instant());
            c.actualizarDatos("Ana en Barbería B", "999333444", reloj.instant());
            return clientes.saveAndFlush(c);
        });
        var fichaBSolo = en("b", () -> clientes.saveAndFlush(new Cliente(soloB, reloj.instant())));

        var escenarioB = crearEscenario("b");
        crearReserva("b", fichaBCompartida, escenarioB, reloj.instant().minus(Duration.ofDays(1)), EstadoReserva.COMPLETADA);
        crearReserva("b", fichaBSolo, escenarioB, reloj.instant().plus(Duration.ofDays(1)), EstadoReserva.CONFIRMADA);

        var gestor = actorGestor(RolNegocio.PROPIETARIO);
        var listaA = en("a", () -> controlador.listar(null, false, 0, 20, gestor));
        assertThat(listaA.contenido()).singleElement().satisfies(r -> {
            assertThat(r.id()).isEqualTo(fichaA.getId());
            assertThat(r.nombre()).isEqualTo("Ana en Barbería A");
            assertThat(r.telefono()).isEqualTo("999111222");
            assertThat(r.citas()).isZero();
            assertThat(r.completadas()).isZero();
            assertThat(r.ultimaVisita()).isNull();
            assertThat(r.proximaCita()).isNull();
        });

        var listaB = en("b", () -> controlador.listar(null, false, 0, 20, gestor));
        assertThat(listaB.contenido()).hasSize(2)
                .extracting(ClienteResumenDto::id)
                .containsExactly(fichaBCompartida.getId(), fichaBSolo.getId());
        assertThat(listaB.contenido().getFirst().citas()).isEqualTo(1);
        assertThat(listaB.contenido().getFirst().completadas()).isEqualTo(1);
    }

    @Test
    void busqueda_porNombreYTelefonoSinDistinguirMayusculas_escapaComodinesYValidaLongitud() {
        en("a", () -> {
            fichaLocal("Promo 50% descuento", "999111001", true);
            fichaLocal("Promo 500 descuento", "999111002", true);
            fichaLocal("Cliente A_1", "999222001", true);
            fichaLocal("Cliente AB1", "999222002", true);
            fichaLocal("Cliente !vip", "999333001", true);
            fichaLocal("Cliente xvip", "999333002", true);
            return null;
        });
        var gestor = actorGestor(RolNegocio.PROPIETARIO);

        assertThat(en("a", () -> controlador.listar("  promo 50%  ", true, 0, 20, gestor)).contenido())
                .extracting(ClienteResumenDto::nombre)
                .containsExactly("Promo 50% descuento");
        assertThat(en("a", () -> controlador.listar("a_1", true, 0, 20, gestor)).contenido())
                .extracting(ClienteResumenDto::nombre)
                .containsExactly("Cliente A_1");
        assertThat(en("a", () -> controlador.listar("!VIP", true, 0, 20, gestor)).contenido())
                .extracting(ClienteResumenDto::nombre)
                .containsExactly("Cliente !vip");
        assertThat(en("a", () -> controlador.listar("222002", true, 0, 20, gestor)).contenido())
                .extracting(ClienteResumenDto::nombre)
                .containsExactly("Cliente AB1");
        assertThat(en("a", () -> controlador.listar("   ", true, 0, 20, gestor)).totalElementos())
                .isEqualTo(6);

        for (String invalida : List.of("a", " x ", "x".repeat(61))) {
            assertThatThrownBy(() -> en("a", () -> controlador.listar(invalida, true, 0, 20, gestor)))
                    .isInstanceOfSatisfying(NegocioException.class,
                            e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.VALIDACION));
        }
    }

    @Test
    void activosYAnonimizadas_porDefectoSoloActivas_falseIncluyeInactivasPeroNuncaAnonimizadas() {
        var activa = en("a", () -> fichaLocal("Activa Local", "999000010", true));
        var inactiva = en("a", () -> fichaLocal("Inactiva Local", "999000020", false));
        en("a", () -> {
            long idAnon = fichaLocal("Cliente eliminado", "999000030", false);
            jdbc.update("update cliente set anonimizada_en = ? where id = ?",
                    Timestamp.from(reloj.instant()), idAnon);
            return null;
        });
        var gestor = actorGestor(RolNegocio.PROPIETARIO);

        var soloActivos = en("a", () -> controlador.listar(null, true, 0, 20, gestor));
        assertThat(soloActivos.contenido()).singleElement().satisfies(c -> {
            assertThat(c.id()).isEqualTo(activa);
            assertThat(c.tieneCuenta()).isFalse();
            assertThat(c.activo()).isTrue();
        });

        var todos = en("a", () -> controlador.listar(null, false, 0, 20, gestor));
        assertThat(todos.contenido()).extracting(ClienteResumenDto::id).containsExactly(activa, inactiva);

        var buscarEliminado = en("a", () -> controlador.listar("eliminado", false, 0, 20, gestor));
        assertThat(buscarEliminado.contenido()).isEmpty();
    }

    @Test
    void recuentos_estadosMezcladosYUltimaVisitaCompletada() {
        var escenario = crearEscenario("a");
        var conCitas = en("a", () -> clientes.saveAndFlush(new Cliente(persona("con-citas", "999500001"), reloj.instant())));
        var sinCitas = en("a", () -> clientes.saveAndFlush(new Cliente(persona("sin-citas", "999500002"), reloj.instant())));

        Instant ahora = reloj.instant();
        Instant primeraCompletada = ahora.minus(Duration.ofDays(10));
        Instant ultimaCompletada = ahora.minus(Duration.ofDays(3));
        crearReserva("a", conCitas, escenario, primeraCompletada, EstadoReserva.COMPLETADA);
        crearReserva("a", conCitas, escenario, ultimaCompletada, EstadoReserva.COMPLETADA);
        crearReserva("a", conCitas, escenario, ahora.minus(Duration.ofDays(2)), EstadoReserva.NO_ASISTIO);
        crearReserva("a", conCitas, escenario, ahora.minus(Duration.ofDays(1)), EstadoReserva.CANCELADA);
        crearReserva("a", conCitas, escenario, ahora.plus(Duration.ofDays(4)), EstadoReserva.CANCELADA);
        crearReserva("a", conCitas, escenario, ahora.minus(Duration.ofHours(1)), EstadoReserva.EN_ATENCION);
        crearReserva("a", conCitas, escenario, ahora.plus(Duration.ofDays(2)), EstadoReserva.CONFIRMADA);
        Instant proxima = ahora.plus(Duration.ofDays(1));
        crearReserva("a", conCitas, escenario, proxima, EstadoReserva.PENDIENTE);

        var gestor = actorGestor(RolNegocio.PROPIETARIO);
        var pagina = en("a", () -> controlador.listar(null, true, 0, 20, gestor));
        assertThat(pagina.contenido()).hasSize(2);

        var resumenConCitas = pagina.contenido().stream()
                .filter(c -> c.id() == conCitas.getId()).findFirst().orElseThrow();
        assertThat(resumenConCitas.citas()).isEqualTo(8);
        assertThat(resumenConCitas.completadas()).isEqualTo(2);
        assertThat(resumenConCitas.inasistencias()).isEqualTo(1);
        assertThat(resumenConCitas.canceladas()).isEqualTo(2);
        assertThat(resumenConCitas.ultimaVisita()).isEqualTo(TiempoNegocio.aLima(ultimaCompletada));
        assertThat(resumenConCitas.proximaCita()).isEqualTo(TiempoNegocio.aLima(proxima));

        var resumenSinCitas = pagina.contenido().stream()
                .filter(c -> c.id() == sinCitas.getId()).findFirst().orElseThrow();
        assertThat(resumenSinCitas.citas()).isZero();
        assertThat(resumenSinCitas.completadas()).isZero();
        assertThat(resumenSinCitas.inasistencias()).isZero();
        assertThat(resumenSinCitas.canceladas()).isZero();
        assertThat(resumenSinCitas.ultimaVisita()).isNull();
        assertThat(resumenSinCitas.proximaCita()).isNull();
    }

    @Test
    void proximaCita_segunRelojFijo_soloPendienteOConfirmadaFuturaMasCercana() {
        var escenario = crearEscenario("a");
        var ficha = en("a", () -> clientes.saveAndFlush(new Cliente(persona("reloj-fijo", "999600001"), reloj.instant())));

        Instant base = reloj.instant();
        crearReserva("a", ficha, escenario, base.minus(Duration.ofHours(2)), EstadoReserva.CONFIRMADA);
        crearReserva("a", ficha, escenario, base, EstadoReserva.PENDIENTE);
        crearReserva("a", ficha, escenario, base.plus(Duration.ofMinutes(30)), EstadoReserva.CANCELADA);
        Instant citaMas1h = base.plus(Duration.ofHours(1));
        Instant citaMas3h = base.plus(Duration.ofHours(3));
        crearReserva("a", ficha, escenario, citaMas3h, EstadoReserva.CONFIRMADA);
        crearReserva("a", ficha, escenario, citaMas1h, EstadoReserva.PENDIENTE);

        var gestor = actorGestor(RolNegocio.PROPIETARIO);
        var antes = en("a", () -> controlador.listar(null, true, 0, 20, gestor)).contenido().getFirst();
        assertThat(antes.proximaCita()).isEqualTo(TiempoNegocio.aLima(citaMas1h));

        reloj.adelantar(Duration.ofMinutes(90));
        var despues = en("a", () -> controlador.listar(null, true, 0, 20, gestor)).contenido().getFirst();
        assertThat(despues.proximaCita()).isEqualTo(TiempoNegocio.aLima(citaMas3h));

        reloj.adelantar(Duration.ofHours(3));
        var sinFuturas = en("a", () -> controlador.listar(null, true, 0, 20, gestor)).contenido().getFirst();
        assertThat(sinFuturas.proximaCita()).isNull();
    }

    @Test
    void paginacionYConsultas_ordenPorNombreEId_unaSolaConsultaAgregadaSinNMasUnoNiFetch() {
        var escenario = crearEscenario("a");
        long t1 = en("a", () -> fichaLocal("Beatriz", "999700001", true));
        long t2 = en("a", () -> fichaLocal("Beatriz", "999700002", true));
        long a1 = en("a", () -> fichaLocal("Alberto", "999700003", true));
        long c1 = en("a", () -> fichaLocal("Carlos", "999700004", true));

        en("a", () -> {
            for (long id : List.of(a1, t1, t2, c1)) {
                var ficha = clientes.findById(id).orElseThrow();
                crearReservaEnContexto(ficha, escenario, reloj.instant().plus(Duration.ofHours(id)), EstadoReserva.CONFIRMADA);
            }
            return null;
        });

        var gestor = actorGestor(RolNegocio.PROPIETARIO);
        SqlPruebas.limpiar();
        var p0 = en("a", () -> controlador.listar(null, true, 0, 2, gestor));
        var sentencias = SqlPruebas.sentencias();

        assertThat(p0.pagina()).isZero();
        assertThat(p0.tamano()).isEqualTo(2);
        assertThat(p0.totalElementos()).isEqualTo(4);
        assertThat(p0.totalPaginas()).isEqualTo(2);
        assertThat(p0.contenido()).extracting(ClienteResumenDto::id).containsExactly(a1, t1);

        var consultasReserva = sentencias.stream().filter(s -> s.contains("from reserva")).toList();
        assertThat(consultasReserva).singleElement().satisfies(s -> assertThat(s).contains("group by"));
        var consultasCliente = sentencias.stream()
                .filter(s -> s.contains("from cliente") && !s.contains("count(")).toList();
        assertThat(consultasCliente).singleElement().satisfies(s -> {
            assertThat(s).doesNotContain("join usuario");
            assertThat(s).doesNotContain("join reserva");
        });

        var p1 = en("a", () -> controlador.listar(null, true, 1, 2, gestor));
        assertThat(p1.contenido()).extracting(ClienteResumenDto::id).containsExactly(t2, c1);

        assertThatThrownBy(() -> en("a", () -> controlador.listar(null, true, -1, 20, gestor)))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.VALIDACION));
        assertThatThrownBy(() -> en("a", () -> controlador.listar(null, true, 0, 0, gestor)))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.VALIDACION));
        assertThatThrownBy(() -> en("a", () -> controlador.listar(null, true, 0, 101, gestor)))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.codigo()).isEqualTo(ErrorCodigo.VALIDACION));
    }

    private record EscenarioReserva(Usuario creador, Barbero barbero, Servicio servicio) { }

    private EscenarioReserva crearEscenario(String slug) {
        var usuarioBarbero = persona("prof-" + slug, "999800001");
        membresias.save(new Membresia(directorio.buscar(slug).orElseThrow(),
                usuarioBarbero.getId(), RolNegocio.BARBERO, reloj.instant()));
        return en(slug, () -> {
            var barbero = barberos.saveAndFlush(new Barbero(usuarioBarbero, "Corte", reloj.instant()));
            var servicio = servicios.saveAndFlush(new Servicio("Corte " + slug, "Ficticio", (short) 30,
                    new BigDecimal("25.00"), reloj.instant()));
            return new EscenarioReserva(usuarioBarbero, barbero, servicio);
        });
    }

    private void crearReserva(String slug, Cliente ficha, EscenarioReserva escenario, Instant inicio,
            EstadoReserva estado) {
        en(slug, () -> {
            crearReservaEnContexto(ficha, escenario, inicio, estado);
            return null;
        });
    }

    private void crearReservaEnContexto(Cliente ficha, EscenarioReserva escenario, Instant inicio,
            EstadoReserva estado) {
        var r = new Reserva(ficha, escenario.barbero(), escenario.servicio(), inicio,
                EstadoReserva.CONFIRMADA, escenario.creador(), reloj.instant());
        if (estado == EstadoReserva.PENDIENTE) {
            r = new Reserva(ficha, escenario.barbero(), escenario.servicio(), inicio,
                    EstadoReserva.PENDIENTE, escenario.creador(), reloj.instant());
        } else if (estado == EstadoReserva.EN_ATENCION) {
            r.cambiarEstado(EstadoReserva.EN_ATENCION, reloj.instant());
        } else if (estado == EstadoReserva.COMPLETADA) {
            r.cambiarEstado(EstadoReserva.EN_ATENCION, reloj.instant());
            r.cambiarEstado(EstadoReserva.COMPLETADA, reloj.instant());
        } else if (estado == EstadoReserva.CANCELADA) {
            r.cambiarEstado(EstadoReserva.CANCELADA, reloj.instant());
        } else if (estado == EstadoReserva.NO_ASISTIO) {
            r.cambiarEstado(EstadoReserva.NO_ASISTIO, reloj.instant());
        }
        reservas.saveAndFlush(r);
    }

    private long fichaLocal(String nombre, String telefono, boolean activo) {
        return jdbc.queryForObject("""
                insert into cliente(nombre, telefono, activo, creado_en, actualizado_en)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, nombre, telefono, activo,
                Timestamp.from(reloj.instant()), Timestamp.from(reloj.instant()));
    }

    private UsuarioAutenticado actorGestor(RolNegocio rolNegocio) {
        return new UsuarioAutenticado(1L, Rol.ADMIN, Optional.empty(), false,
                RolPlataforma.NINGUNO, Optional.of(rolNegocio));
    }

    private <T> T en(String slug, Supplier<T> accion) {
        return ejecutor.ejecutar(slug, () -> new TransactionTemplate(gestor).execute(tx -> accion.get()));
    }

    private Usuario persona(String alias, String telefono) {
        return usuarios.saveAndFlush(new Usuario("Persona " + alias, alias + "@ejemplo.test", telefono,
                "hash-ficticio-no-utilizable", Rol.CLIENTE, reloj.instant(), reloj.instant()));
    }

    private Cookie sesion(Usuario usuario) {
        return new Cookie("BT_SESION", jwt.emitir(usuario));
    }
}
