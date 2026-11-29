package pe.barberturno.demo;

import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.common.tenancy.ContextoNegocio;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de aislamiento multitenant por HTTP real con sesión sobre el escenario piloto
 * de Barbería Elegant y Barbería Kusi (V2-DA-152).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.minimum-idle=1",
        "barberturno.admin.correo=",
        "barberturno.admin.password=",
        "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false",
        "BT_PILOTO_PASSWORD="
})
@ActiveProfiles({"test", "piloto"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PilotoAislamientoIT {

    private static final String CLAVE = "ClavePilotoAislamiento32";
    private static final String DESDE = "2026-09-20";
    private static final String HASTA = "2026-10-05";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ContextoNegocio contexto;

    @Autowired
    private EjecutorEnNegocio ejecutor;

    @Autowired
    private DirectorioNegocios directorio;

    @Autowired
    private PlatformTransactionManager gestor;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JdbcNegocioPruebas sql;

    @Autowired
    private DatosPilotoService datosPiloto;

    @Autowired
    private RelojAjustable reloj;

    @Autowired
    private JsonMapper mapper;

    @BeforeEach
    void prepararPiloto() {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
        new DatosPilotoRunner(datosPiloto, ejecutor, CLAVE).run(new DefaultApplicationArguments());
    }

    @AfterEach
    void limpiarPiloto() {
        assertThat(contexto.delimitado()).isFalse();
        LimpiezaBaseDatos.limpiar(sql);
    }

    /**
     * Comprueba que cada papel de Elegant (propietario, encargado, barbero y cliente) recibe
     * 403 o 404 al intentar leer o modificar recursos de Kusi por {@code /api/n/kusi/…},
     * sin filtrar datos de Kusi en el cuerpo, y que usar el id de una reserva de Kusi por
     * la ruta de Elegant responde 404 sin alterar la huella de Kusi.
     *
     * @param correoActor correo de la cuenta de Elegant que realiza los intentos
     * @throws Exception si falla la petición HTTP
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "propietario.elegant@ejemplo.test",
            "encargado.elegant@ejemplo.test",
            "barbero1.elegant@ejemplo.test",
            "cliente1.elegant@ejemplo.test"
    })
    void papelesDeElegant_intentosDeLecturaYModificacionSobreKusi_rechazanCon403O404SinFiltracion(
            String correoActor) throws Exception {
        comprobarAislamientoCruzado(correoActor, "elegant", "kusi",
                List.of("Barbería Kusi", "Corte urbano Kusi", "Camila Vargas", "Andrés Huamaní"));
    }

    /**
     * Comprueba en sentido inverso que cada papel de Kusi (propietario, encargado, barbero y cliente)
     * recibe 403 o 404 al intentar leer o modificar recursos de Elegant por {@code /api/n/elegant/…},
     * sin filtrar datos de Elegant, y que usar el id de una reserva de Elegant por la ruta de Kusi
     * responde 404 sin alterar la huella de Elegant.
     *
     * @param correoActor correo de la cuenta de Kusi que realiza los intentos
     * @throws Exception si falla la petición HTTP
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "propietario.kusi@ejemplo.test",
            "encargado.kusi@ejemplo.test",
            "barbero1.kusi@ejemplo.test",
            "cliente1.kusi@ejemplo.test"
    })
    void papelesDeKusi_intentosDeLecturaYModificacionSobreElegant_rechazanCon403O404SinFiltracion(
            String correoActor) throws Exception {
        comprobarAislamientoCruzado(correoActor, "kusi", "elegant",
                List.of("Barbería Elegant", "Corte clásico Elegant", "Ana Torres", "Carlos Flores"));
    }

    /**
     * Comprueba que Valeria Quispe ({@code valeria.compartida@ejemplo.test}) ve en Elegant
     * la agenda completa de todos los barberos y puede realizar operaciones de gestión como encargada,
     * mientras que en Kusi solo ve su propia agenda de barbera, recibe 404 ante reservas de otros
     * barberos de Kusi y recibe 403 en todas las rutas de gestión de Kusi.
     *
     * @throws Exception si falla la petición HTTP
     */
    @Test
    void valeriaCompartida_enElegantVeAgendaCompletaYGestiona_enKusiSoloSuAgendaY403EnGestion()
            throws Exception {
        Cookie sesion = login(DatosPilotoService.CORREO_VALERIA);

        // 1. En Elegant actúa como ENCARGADO (rol efectivo ADMIN)
        mvc.perform(get("/api/n/elegant/sesion").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN"))
                .andExpect(jsonPath("$.rolNegocio").value("ENCARGADO"))
                .andExpect(jsonPath("$.barberoId").isEmpty());

        // Ve la agenda completa de Elegant (5 reservas entre ambos barberos de Elegant)
        MvcResult agendaElegant = mvc.perform(get("/api/n/elegant/reservas")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(5))
                .andReturn();
        var nodoAgendaElegant = mapper.readTree(agendaElegant.getResponse().getContentAsString());
        var barberosEnAgendaElegant = new ArrayList<Long>();
        for (var item : nodoAgendaElegant.get("contenido")) {
            barberosEnAgendaElegant.add(item.get("barbero").get("id").asLong());
        }
        assertThat(barberosEnAgendaElegant.stream().distinct().count()).isEqualTo(2L);

        // En Elegant puede buscar citas con q, listar y ver fichas de clientes, equipo, reporte, Excel y editar servicios
        mvc.perform(get("/api/n/elegant/reservas")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA)
                .param("q", "Ana Torres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1));

        mvc.perform(get("/api/n/elegant/clientes").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(5));

        long fichaElegant = en("elegant", () -> jdbc.queryForObject(
                "select id from cliente order by id limit 1", Long.class));
        mvc.perform(get("/api/n/elegant/clientes/" + fichaElegant).cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(fichaElegant));

        mvc.perform(get("/api/n/elegant/equipo").cookie(sesion))
                .andExpect(status().isOk());

        mvc.perform(get("/api/n/elegant/reportes/resumen")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA))
                .andExpect(status().isOk());

        MvcResult excelElegant = mvc.perform(get("/api/n/elegant/reportes/resumen.xlsx")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(excelElegant.getResponse().getContentAsByteArray()).isNotEmpty();

        long servicioElegant = en("elegant", () -> jdbc.queryForObject(
                "select id from servicio where nombre = 'Corte clásico Elegant'", Long.class));
        mvc.perform(csrf(put("/api/n/elegant/servicios/" + servicioElegant)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "nombre": "Corte clásico Elegant",
                          "descripcion": "Corte tradicional actualizado por encargada (ficticio)",
                          "duracionMin": 30,
                          "precio": 26.00
                        }
                        """), sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precio").value(26.0));

        // 2. En Kusi actúa exclusivamente como BARBERO
        long barberoValeriaKusi = en("kusi", () -> jdbc.queryForObject(
                "select b.id from barbero b join usuario u on u.id = b.usuario_id where u.correo = ?",
                Long.class, DatosPilotoService.CORREO_VALERIA));
        long otroBarberoKusi = en("kusi", () -> jdbc.queryForObject(
                "select b.id from barbero b join usuario u on u.id = b.usuario_id where u.correo = 'barbero1.kusi@ejemplo.test'",
                Long.class));

        mvc.perform(get("/api/n/kusi/sesion").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("BARBERO"))
                .andExpect(jsonPath("$.rolNegocio").value("BARBERO"))
                .andExpect(jsonPath("$.barberoId").value(barberoValeriaKusi));

        // En Kusi solo ve su propia agenda de barbera (las 2 reservas asignadas a ella)
        MvcResult agendaKusi = mvc.perform(get("/api/n/kusi/reservas")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2))
                .andReturn();
        var nodoAgendaKusi = mapper.readTree(agendaKusi.getResponse().getContentAsString());
        for (var item : nodoAgendaKusi.get("contenido")) {
            assertThat(item.get("barbero").get("id").asLong()).isEqualTo(barberoValeriaKusi);
        }

        // Reserva asignada a otro barbero de Kusi -> 404 NO_ENCONTRADO
        long reservaOtroBarberoKusi = en("kusi", () -> jdbc.queryForObject(
                "select id from reserva where barbero_id = ? order by id limit 1",
                Long.class, otroBarberoKusi));
        mvc.perform(get("/api/n/kusi/reservas/" + reservaOtroBarberoKusi).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        // Filtrar otro barbero o buscar con q en Kusi -> 403 PROHIBIDO
        mvc.perform(get("/api/n/kusi/reservas")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA)
                .param("barberoId", Long.toString(otroBarberoKusi)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));

        mvc.perform(get("/api/n/kusi/reservas")
                .cookie(sesion)
                .param("desde", DESDE)
                .param("hasta", HASTA)
                .param("q", "Camila"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));

        // Gestión en Kusi (clientes, ficha, servicios, equipo, invitar, cambiar rol, reporte, Excel) -> 403 PROHIBIDO
        long fichaKusi = en("kusi", () -> jdbc.queryForObject(
                "select id from cliente order by id limit 1", Long.class));
        long servicioKusi = en("kusi", () -> jdbc.queryForObject(
                "select id from servicio order by id limit 1", Long.class));
        long membresiaKusi = jdbc.queryForObject(
                "select id from membresia where negocio_id = ? and rol = 'BARBERO' order by id limit 1",
                Long.class, directorio.buscar("kusi").orElseThrow());

        var huellaKusiAntes = huella("kusi");

        for (MockHttpServletRequestBuilder lecturaGestion : List.of(
                get("/api/n/kusi/clientes"),
                get("/api/n/kusi/clientes/" + fichaKusi),
                get("/api/n/kusi/equipo"),
                get("/api/n/kusi/invitaciones"),
                get("/api/n/kusi/configuracion"),
                get("/api/n/kusi/reportes/resumen").param("desde", DESDE).param("hasta", HASTA),
                get("/api/n/kusi/reportes/resumen.xlsx").param("desde", DESDE).param("hasta", HASTA))) {
            mvc.perform(lecturaGestion.cookie(sesion))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        }

        for (MockHttpServletRequestBuilder escrituraGestion : List.of(
                post("/api/n/kusi/servicios").content("""
                        {"nombre":"Nuevo","descripcion":"Ficticio","duracionMin":30,"precio":20.00}
                        """),
                put("/api/n/kusi/servicios/" + servicioKusi).content("""
                        {"nombre":"Editado","descripcion":"Ficticio","duracionMin":30,"precio":20.00}
                        """),
                patch("/api/n/kusi/servicios/" + servicioKusi + "/estado").content("{\"activo\":false}"),
                post("/api/n/kusi/invitaciones").content("""
                        {"correo":"invitado.valeria@ejemplo.test","rol":"BARBERO"}
                        """),
                patch("/api/n/kusi/equipo/" + membresiaKusi + "/rol").content("{\"rol\":\"ENCARGADO\"}"))) {
            mvc.perform(csrf(escrituraGestion.contentType(MediaType.APPLICATION_JSON), sesion))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        }

        assertThat(huella("kusi")).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que Diego Huamán ({@code diego.compartido@ejemplo.test}) solo ve en cada negocio
     * sus propias reservas de ese negocio y recibe 404 al consultar su reserva del otro negocio
     * o reservas de otros clientes.
     *
     * @throws Exception si falla la petición HTTP
     */
    @Test
    void diegoCompartido_enCadaNegocioSoloVeSusReservasDeEseNegocio() throws Exception {
        Cookie sesion = login(DatosPilotoService.CORREO_DIEGO);

        long reservaDiegoElegant = en("elegant", () -> jdbc.queryForObject(
                "select r.id from reserva r join cliente c on c.id = r.cliente_id join usuario u on u.id = c.usuario_id where u.correo = ?",
                Long.class, DatosPilotoService.CORREO_DIEGO));
        long reservaOtroElegant = en("elegant", () -> jdbc.queryForObject(
                "select r.id from reserva r join cliente c on c.id = r.cliente_id join usuario u on u.id = c.usuario_id where u.correo <> ? order by r.id limit 1",
                Long.class, DatosPilotoService.CORREO_DIEGO));

        long reservaDiegoKusi = en("kusi", () -> jdbc.queryForObject(
                "select r.id from reserva r join cliente c on c.id = r.cliente_id join usuario u on u.id = c.usuario_id where u.correo = ?",
                Long.class, DatosPilotoService.CORREO_DIEGO));
        long reservaOtroKusi = en("kusi", () -> jdbc.queryForObject(
                "select r.id from reserva r join cliente c on c.id = r.cliente_id join usuario u on u.id = c.usuario_id where u.correo <> ? order by r.id limit 1",
                Long.class, DatosPilotoService.CORREO_DIEGO));

        // En Elegant solo ve su reserva de Elegant
        mvc.perform(get("/api/n/elegant/reservas/mias").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(reservaDiegoElegant))
                .andExpect(jsonPath("$.contenido[0].servicio.nombre").value("Corte clásico Elegant"));

        mvc.perform(get("/api/n/elegant/reservas/" + reservaDiegoElegant).cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservaDiegoElegant));

        mvc.perform(get("/api/n/elegant/reservas/" + reservaDiegoKusi).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        mvc.perform(get("/api/n/elegant/reservas/" + reservaOtroElegant).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        // En Kusi solo ve su reserva de Kusi
        mvc.perform(get("/api/n/kusi/reservas/mias").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(reservaDiegoKusi))
                .andExpect(jsonPath("$.contenido[0].servicio.nombre").value("Corte urbano Kusi"));

        mvc.perform(get("/api/n/kusi/reservas/" + reservaDiegoKusi).cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservaDiegoKusi));

        mvc.perform(get("/api/n/kusi/reservas/" + reservaDiegoElegant).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        mvc.perform(get("/api/n/kusi/reservas/" + reservaOtroKusi).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
    }

    /**
     * Comprueba que las búsquedas de Citas y Clientes en Elegant con el nombre de clientes
     * que solo existen en Kusi devuelven 0 resultados, y viceversa.
     *
     * @throws Exception si falla la petición HTTP
     */
    @Test
    void busquedasDeCitasYClientes_conNombreDeClienteExclusivoDelOtroNegocio_devuelvenCeroResultados()
            throws Exception {
        Cookie sesionPropietarioElegant = login("propietario.elegant@ejemplo.test");
        for (String clienteSoloEnKusi : List.of(
                "Camila Vargas", "Sebastián Soto", "Mariana Cáceres", "Joaquín Palomino")) {
            mvc.perform(get("/api/n/elegant/reservas")
                    .cookie(sesionPropietarioElegant)
                    .param("desde", DESDE)
                    .param("hasta", HASTA)
                    .param("q", clienteSoloEnKusi))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(0))
                    .andExpect(jsonPath("$.contenido").isEmpty());

            mvc.perform(get("/api/n/elegant/clientes")
                    .cookie(sesionPropietarioElegant)
                    .param("q", clienteSoloEnKusi))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(0))
                    .andExpect(jsonPath("$.contenido").isEmpty());
        }

        Cookie sesionPropietarioKusi = login("propietario.kusi@ejemplo.test");
        for (String clienteSoloEnElegant : List.of(
                "Ana Torres", "Luis Gómez", "Sofía Medina", "Jorge Chávez")) {
            mvc.perform(get("/api/n/kusi/reservas")
                    .cookie(sesionPropietarioKusi)
                    .param("desde", DESDE)
                    .param("hasta", HASTA)
                    .param("q", clienteSoloEnElegant))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(0))
                    .andExpect(jsonPath("$.contenido").isEmpty());

            mvc.perform(get("/api/n/kusi/clientes")
                    .cookie(sesionPropietarioKusi)
                    .param("q", clienteSoloEnElegant))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(0))
                    .andExpect(jsonPath("$.contenido").isEmpty());
        }
    }

    private void comprobarAislamientoCruzado(String correoActor, String slugPropio, String slugAjeno,
            List<String> textosProhibidosAjenos) throws Exception {
        Cookie sesion = login(correoActor);

        long idNegocioAjeno = directorio.buscar(slugAjeno).orElseThrow();
        long reservaAjenaConfirmada = en(slugAjeno, () -> jdbc.queryForObject(
                "select id from reserva where estado = 'CONFIRMADA' order by id limit 1", Long.class));
        long fichaAjena = en(slugAjeno, () -> jdbc.queryForObject(
                "select id from cliente order by id limit 1", Long.class));
        long clienteUsuarioAjeno = en(slugAjeno, () -> jdbc.queryForObject(
                "select usuario_id from cliente order by id limit 1", Long.class));
        long servicioAjeno = en(slugAjeno, () -> jdbc.queryForObject(
                "select id from servicio order by id limit 1", Long.class));
        long barberoAjeno = en(slugAjeno, () -> jdbc.queryForObject(
                "select id from barbero order by id limit 1", Long.class));
        long membresiaAjena = jdbc.queryForObject(
                "select id from membresia where negocio_id = ? and rol = 'BARBERO' order by id limit 1",
                Long.class, idNegocioAjeno);

        // Desactivar temporalmente un servicio adicional en el negocio ajeno no debe exponerlo
        // al consultar el catálogo público con incluirInactivos=true desde una sesión sin rol local
        var huellaAjenaAntes = huella(slugAjeno);

        String baseAjena = "/api/n/" + slugAjeno;
        String basePropia = "/api/n/" + slugPropio;

        // 1. Lecturas protegidas sobre el otro negocio (/api/n/{slugAjeno}/...):
        //    reservas, una reserva por id, citas con búsqueda, clientes y una ficha,
        //    servicios/recursos de gestión, equipo, reporte y Excel -> 403 o 404 sin datos ajenos
        List<MockHttpServletRequestBuilder> lecturasAjenas = List.of(
                get(baseAjena + "/reservas").param("desde", DESDE).param("hasta", HASTA),
                get(baseAjena + "/reservas/mias"),
                get(baseAjena + "/reservas/" + reservaAjenaConfirmada),
                get(baseAjena + "/reservas/" + reservaAjenaConfirmada + "/auditoria"),
                get(baseAjena + "/reservas").param("desde", DESDE).param("hasta", HASTA).param("q", "fictic"),
                get(baseAjena + "/clientes"),
                get(baseAjena + "/clientes").param("q", "fictic"),
                get(baseAjena + "/clientes/" + fichaAjena),
                get(baseAjena + "/servicios/" + servicioAjeno),
                get(baseAjena + "/configuracion"),
                get(baseAjena + "/barberos/" + barberoAjeno + "/jornadas"),
                get(baseAjena + "/barberos/" + barberoAjeno + "/bloqueos").param("desde", DESDE).param("hasta", HASTA),
                get(baseAjena + "/invitaciones"),
                get(baseAjena + "/usuarios"),
                get(baseAjena + "/equipo"),
                get(baseAjena + "/reportes/resumen").param("desde", DESDE).param("hasta", HASTA),
                get(baseAjena + "/reportes/resumen.xlsx").param("desde", DESDE).param("hasta", HASTA));

        for (MockHttpServletRequestBuilder lectura : lecturasAjenas) {
            MvcResult respuesta = mvc.perform(lectura.cookie(sesion)).andReturn();
            int estado = respuesta.getResponse().getStatus();
            String cuerpo = respuesta.getResponse().getContentAsString();
            assertThat(estado).as("Estado en lectura cruzada: %s", cuerpo).isIn(403, 404);
            for (String prohibido : textosProhibidosAjenos) {
                assertThat(cuerpo).doesNotContain(prohibido);
            }
        }

        // 2. Modificaciones sobre el otro negocio (/api/n/{slugAjeno}/...):
        //    crear y cancelar reservas, editar servicio, invitar, cambiar rol -> 403 o 404 sin datos ajenos
        List<MockHttpServletRequestBuilder> escriturasAjenas = List.of(
                post(baseAjena + "/reservas").content("""
                        {
                          "servicioId": %d,
                          "barberoId": %d,
                          "inicio": "2026-10-02T11:00:00-05:00"
                        }
                        """.formatted(servicioAjeno, barberoAjeno)),
                post(baseAjena + "/reservas").content("""
                        {
                          "servicioId": %d,
                          "barberoId": %d,
                          "clienteId": %d,
                          "inicio": "2026-10-02T11:00:00-05:00"
                        }
                        """.formatted(servicioAjeno, barberoAjeno, clienteUsuarioAjeno)),
                post(baseAjena + "/reservas/" + reservaAjenaConfirmada + "/cancelacion").content("""
                        {
                          "version": 0,
                          "motivo": "Intento cruzado no autorizado"
                        }
                        """),
                post(baseAjena + "/servicios").content("""
                        {
                          "nombre": "Servicio intruso",
                          "descripcion": "Intento cruzado (ficticio)",
                          "duracionMin": 30,
                          "precio": 20.00
                        }
                        """),
                put(baseAjena + "/servicios/" + servicioAjeno).content("""
                        {
                          "nombre": "Servicio alterado",
                          "descripcion": "Intento cruzado (ficticio)",
                          "duracionMin": 30,
                          "precio": 20.00
                        }
                        """),
                patch(baseAjena + "/servicios/" + servicioAjeno + "/estado").content("{\"activo\":false}"),
                post(baseAjena + "/invitaciones").content("""
                        {
                          "correo": "intruso.cruzado@ejemplo.test",
                          "rol": "BARBERO"
                        }
                        """),
                patch(baseAjena + "/equipo/" + membresiaAjena + "/rol").content("{\"rol\":\"ENCARGADO\"}"),
                post(baseAjena + "/equipo/" + membresiaAjena + "/revocacion"));

        for (MockHttpServletRequestBuilder escritura : escriturasAjenas) {
            MvcResult respuesta = mvc.perform(
                    csrf(escritura.contentType(MediaType.APPLICATION_JSON), sesion)).andReturn();
            int estado = respuesta.getResponse().getStatus();
            String cuerpo = respuesta.getResponse().getContentAsString();
            assertThat(estado).as("Estado en escritura cruzada: %s", cuerpo).isIn(403, 404);
            for (String prohibido : textosProhibidosAjenos) {
                assertThat(cuerpo).doesNotContain(prohibido);
            }
        }

        // 3. Usar el id de una reserva del otro negocio por la ruta del negocio propio -> 404 NO_ENCONTRADO
        mvc.perform(get(basePropia + "/reservas/" + reservaAjenaConfirmada).cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        mvc.perform(get(basePropia + "/reservas/" + reservaAjenaConfirmada + "/auditoria").cookie(sesion))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        int estadoCancelacionIdAjeno = correoActor.startsWith("barbero") ? 403 : 404;
        String codigoCancelacionIdAjeno = correoActor.startsWith("barbero") ? "PROHIBIDO" : "NO_ENCONTRADO";
        mvc.perform(csrf(post(basePropia + "/reservas/" + reservaAjenaConfirmada + "/cancelacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0,\"motivo\":\"Intento con id ajeno\"}"), sesion))
                .andExpect(status().is(estadoCancelacionIdAjeno))
                .andExpect(jsonPath("$.codigo").value(codigoCancelacionIdAjeno));

        if (correoActor.startsWith("propietario") || correoActor.startsWith("encargado")) {
            mvc.perform(get(basePropia + "/clientes/" + fichaAjena).cookie(sesion))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

            mvc.perform(csrf(put(basePropia + "/servicios/" + servicioAjeno)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {
                              "nombre": "Servicio cruzado",
                              "descripcion": "Intento con id ajeno (ficticio)",
                              "duracionMin": 30,
                              "precio": 20.00
                            }
                            """), sesion))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
        }

        assertThat(huella(slugAjeno)).isEqualTo(huellaAjenaAntes);
    }

    private Cookie login(String correo) throws Exception {
        MvcResult resultado = mvc.perform(csrf(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + correo + "\",\"password\":\"" + CLAVE + "\"}"), null))
                .andExpect(status().isOk())
                .andReturn();
        Cookie sesion = resultado.getResponse().getCookie("BT_SESION");
        assertThat(sesion).isNotNull();
        return sesion;
    }

    private MockHttpServletRequestBuilder csrf(MockHttpServletRequestBuilder solicitud, Cookie sesion)
            throws Exception {
        Cookie token = mvc.perform(get("/api/auth/sesion"))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(token).isNotNull();
        if (sesion != null) {
            solicitud.cookie(sesion);
        }
        return solicitud.cookie(token).header("X-XSRF-TOKEN", token.getValue());
    }

    private <T> T en(String slug, Supplier<T> accion) {
        return ejecutor.ejecutar(slug, () -> new TransactionTemplate(gestor).execute(tx -> accion.get()));
    }

    private Map<String, Object> huella(String slug) {
        return en(slug, () -> {
            var resultado = new LinkedHashMap<String, Object>();
            for (String tabla : List.of("cliente", "servicio", "barbero", "jornada", "bloqueo",
                    "reserva", "auditoria_reserva", "notificacion")) {
                resultado.put(tabla, jdbc.queryForList("select * from " + tabla + " order by id"));
            }
            resultado.put("membresia", jdbc.queryForList(
                    "select * from membresia where negocio_id = ? order by id",
                    directorio.buscar(slug).orElseThrow()));
            resultado.put("invitacion", jdbc.queryForList(
                    "select * from invitacion where negocio_id = ? order by id",
                    directorio.buscar(slug).orElseThrow()));
            return resultado;
        });
    }
}
