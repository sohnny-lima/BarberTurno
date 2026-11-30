package pe.barberturno.platform.respaldo;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.barberturno.common.tenancy.ContextoNegocio;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.demo.DatosPilotoRunner;
import pe.barberturno.demo.DatosPilotoService;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración en PostgreSQL ({@code barberturno_v2_test}) para la exportación lógica
 * de un negocio ({@code GET /api/plataforma/negocios/{id}/exportacion}, V2-DA-157, V2-DA-161).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=2",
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
class ExportacionNegocioIT {

    private static final String CLAVE = "ClavePilotoExportacion32";
    private static final String CORREO_ADMIN = "plataforma.exportacion@ejemplo.test";
    private static final String SECRETO_CANAL_ELEGANT = "token-secreto-meta-elegant-998877";
    private static final String SECRETO_CANAL_KUSI = "token-secreto-meta-kusi-112233";
    private static final byte[] NONCE_ELEGANT = "nonce-elegant-16".getBytes(StandardCharsets.UTF_8);
    private static final byte[] NONCE_KUSI = "nonce-kusi-16-ab".getBytes(StandardCharsets.UTF_8);

    private static final Set<String> TABLAS_TRANSITORIAS_EXCLUIDAS = Set.of(
            "evento_whatsapp_entrante",
            "llamada_ia",
            "operacion_pendiente",
            "turno_ia");

    private static final List<String> TEXTOS_EXCLUSIVOS_KUSI = List.of(
            "Barbería Kusi",
            "Retoque de contornos Kusi",
            "Corte urbano Kusi",
            "Ritual de barba y facial Kusi",
            "Servicio integral Kusi",
            "Mateo Rojas",
            "Lucía Paredes",
            "Andrés Huamaní",
            "Rodrigo Salazar",
            "Camila Vargas",
            "Sebastián Soto",
            "Mariana Cáceres",
            "Joaquín Palomino",
            "Ficha WhatsApp Kusi (ficticia)",
            "Turno IA Kusi (ficticio)",
            "propietario.kusi@ejemplo.test",
            "encargado.kusi@ejemplo.test",
            "barbero1.kusi@ejemplo.test",
            "barbero2.kusi@ejemplo.test",
            "cliente1.kusi@ejemplo.test",
            "cliente2.kusi@ejemplo.test",
            "cliente3.kusi@ejemplo.test",
            "cliente4.kusi@ejemplo.test");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ContextoNegocio contexto;

    @Autowired
    private EjecutorEnNegocio ejecutor;

    @Autowired
    private DirectorioNegocios directorio;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JdbcNegocioPruebas sql;

    @Autowired
    private DatosPilotoService datosPiloto;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private RelojAjustable reloj;

    @Autowired
    private JsonMapper mapper;

    private Usuario adminPlataforma;
    private long elegantId;
    private long kusiId;

    @BeforeEach
    void prepararEscenario() throws Exception {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
        new DatosPilotoRunner(datosPiloto, ejecutor, CLAVE).run(new DefaultApplicationArguments());

        adminPlataforma = new Usuario(
                "Administración Plataforma (ficticio)",
                CORREO_ADMIN,
                null,
                passwords.encode(CLAVE),
                Rol.ADMIN,
                reloj.instant(),
                reloj.instant());
        adminPlataforma.habilitarAdministracionPlataforma();
        adminPlataforma = usuarios.saveAndFlush(adminPlataforma);

        elegantId = directorio.buscar(DatosPilotoService.SLUG_ELEGANT).orElseThrow();
        kusiId = directorio.buscar(DatosPilotoService.SLUG_KUSI).orElseThrow();

        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            Timestamp ahora = Timestamp.from(reloj.instant());
            Timestamp finMes = Timestamp.from(reloj.instant().plusSeconds(30 * 86400L));

            // Sembrar canal_whatsapp con token_cifrado, pago_suscripcion e invitacion en ambos negocios
            j.update("""
                    INSERT INTO public.canal_whatsapp
                        (negocio_id, waba_id, phone_number_id, numero_visible, token_cifrado, estado, creado_en, actualizado_en)
                    VALUES (?, '100001', '200001', '+51999111001', ?, 'ACTIVO', ?, ?)
                    """, elegantId, SECRETO_CANAL_ELEGANT.getBytes(StandardCharsets.UTF_8), ahora, ahora);
            j.update("""
                    INSERT INTO public.canal_whatsapp
                        (negocio_id, waba_id, phone_number_id, numero_visible, token_cifrado, estado, creado_en, actualizado_en)
                    VALUES (?, '100002', '200002', '+51999111002', ?, 'ACTIVO', ?, ?)
                    """, kusiId, SECRETO_CANAL_KUSI.getBytes(StandardCharsets.UTF_8), ahora, ahora);

            j.update("""
                    INSERT INTO public.pago_suscripcion
                        (negocio_id, plan, meses, monto_centimos, moneda, periodo_inicio, periodo_fin, medio, referencia, registrado_por, registrado_en)
                    VALUES (?, 'PLUS', 1, 4000, 'PEN', ?, ?, 'YAPE', 'OP-ELEGANT-1', ?, ?)
                    """, elegantId, ahora, finMes, adminPlataforma.getId(), ahora);
            j.update("""
                    INSERT INTO public.pago_suscripcion
                        (negocio_id, plan, meses, monto_centimos, moneda, periodo_inicio, periodo_fin, medio, referencia, registrado_por, registrado_en)
                    VALUES (?, 'PLUS', 2, 8000, 'PEN', ?, ?, 'PLIN', 'OP-KUSI-1', ?, ?)
                    """, kusiId, ahora, finMes, adminPlataforma.getId(), ahora);

            j.update("""
                    INSERT INTO public.invitacion
                        (negocio_id, correo, rol, token_hash, estado, expira_en, invitada_por, creado_en, actualizado_en)
                    VALUES (?, 'invitado.elegant@ejemplo.test', 'BARBERO', ?, 'PENDIENTE', ?, ?, ?, ?)
                    """, elegantId, new byte[32], finMes, adminPlataforma.getId(), ahora, ahora);
            j.update("""
                    INSERT INTO public.invitacion
                        (negocio_id, correo, rol, token_hash, estado, expira_en, invitada_por, creado_en, actualizado_en)
                    VALUES (?, 'invitado.kusi@ejemplo.test', 'BARBERO', ?, 'PENDIENTE', ?, ?, ?, ?)
                    """, kusiId, new byte[]{1, 2, 3, 4}, finMes, adminPlataforma.getId(), ahora, ahora);

            sembrarWhatsAppEIa(j, elegantId, "Elegant", NONCE_ELEGANT);
            sembrarWhatsAppEIa(j, kusiId, "Kusi", NONCE_KUSI);
        }
    }

    @AfterEach
    void limpiarEscenario() {
        assertThat(contexto.delimitado()).isFalse();
        LimpiezaBaseDatos.limpiar(sql);
    }

    /**
     * Comprueba que la exportación de Barbería Elegant contiene sus filas de todas las tablas
     * exportables con {@code negocio_id} (incluidas {@code conversacion} y {@code mensaje_whatsapp}),
     * excluye las tablas transitorias y de capacidades ({@code operacion_pendiente},
     * {@code evento_whatsapp_entrante}, {@code turno_ia} y {@code llamada_ia}, V2-DA-161) y sus
     * {@code nonce}, no incluye ninguna fila de Barbería Kusi, ningún hash de contraseña ni secreto
     * cifrado de {@code canal_whatsapp}, devuelve adjunto con {@code Cache-Control: no-store} y
     * registra {@code EXPORTAR_NEGOCIO} en {@code auditoria_plataforma}.
     *
     * @throws Exception si falla la petición HTTP
     */
    @Test
    void exportarElegant_contieneTodasSusFilasNingunaDeKusiSinTransitoriasNoncesPasswordsNiSecretosYAudita()
            throws Exception {
        Cookie sesionAdmin = login(CORREO_ADMIN);
        long auditoriasAntes = jdbc.queryForObject(
                "SELECT count(*) FROM public.auditoria_plataforma WHERE accion = 'EXPORTAR_NEGOCIO'", Long.class);

        MvcResult respuesta = mvc.perform(get("/api/plataforma/negocios/" + elegantId + "/exportacion")
                        .cookie(sesionAdmin))
                .andExpect(status().isOk())
                .andReturn();

        String cacheControl = respuesta.getResponse().getHeader(HttpHeaders.CACHE_CONTROL);
        String contentDisposition = respuesta.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        String fechaEsperada = TiempoNegocio.fechaLima(reloj.instant()).toString();
        assertThat(cacheControl).contains("no-store");
        assertThat(contentDisposition)
                .contains("attachment")
                .contains("negocio-elegant-" + fechaEsperada + ".json");
        assertThat(respuesta.getResponse().getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);

        // 1. Auditoría registrada
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM public.auditoria_plataforma WHERE accion = 'EXPORTAR_NEGOCIO'", Long.class))
                .isEqualTo(auditoriasAntes + 1);
        assertThat(jdbc.queryForMap("""
                SELECT actor_id, accion, negocio_id, objetivo_id, creado_en
                FROM public.auditoria_plataforma
                WHERE accion = 'EXPORTAR_NEGOCIO' AND negocio_id = ?
                """, elegantId))
                .containsEntry("actor_id", adminPlataforma.getId())
                .containsEntry("accion", "EXPORTAR_NEGOCIO")
                .containsEntry("negocio_id", elegantId)
                .containsEntry("objetivo_id", null)
                .containsEntry("creado_en", Timestamp.from(reloj.instant()));

        String cuerpo = respuesta.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode raiz = mapper.readTree(cuerpo);

        // 2. Cabecera del formato y versión actual de Flyway
        String versionFlyway = jdbc.queryForObject("""
                SELECT version FROM public.flyway_schema_history
                WHERE success = true AND version IS NOT NULL
                ORDER BY installed_rank DESC LIMIT 1
                """, String.class);
        assertThat(raiz.path("formato").asString()).isEqualTo("barberturno-negocio/1");
        assertThat(raiz.path("exportadoEn").asString()).isEqualTo(reloj.instant().toString());
        assertThat(raiz.path("versionEsquema").asString()).isEqualTo(versionFlyway);

        // 3. Fila de negocio de Elegant
        JsonNode negocioNode = raiz.path("negocio");
        assertThat(negocioNode.path("id").asLong()).isEqualTo(elegantId);
        assertThat(negocioNode.path("slug").asString()).isEqualTo("elegant");
        assertThat(negocioNode.path("nombre").asString()).isEqualTo("Barbería Elegant");

        // 4. Tablas con negocio_id menos las 4 transitorias excluidas (V2-DA-161)
        List<String> tablasEsperadas = jdbc.queryForList("""
                SELECT c.table_name
                FROM information_schema.columns c
                JOIN information_schema.tables t
                  ON t.table_schema = c.table_schema AND t.table_name = c.table_name
                WHERE c.table_schema = 'public'
                  AND c.column_name = 'negocio_id'
                  AND t.table_type = 'BASE TABLE'
                ORDER BY c.table_name
                """, String.class).stream()
                .filter(t -> !TABLAS_TRANSITORIAS_EXCLUIDAS.contains(t))
                .toList();
        JsonNode tablasNode = raiz.path("tablas");
        assertThat(tablasNode.isObject()).isTrue();
        var nombresTablasJson = new ArrayList<String>();
        tablasNode.properties().forEach(e -> nombresTablasJson.add(e.getKey()));
        assertThat(nombresTablasJson)
                .containsExactlyElementsOf(tablasEsperadas)
                .contains("conversacion", "mensaje_whatsapp")
                .doesNotContain("usuario", "operacion_pendiente", "evento_whatsapp_entrante", "turno_ia", "llamada_ia");

        // 5. Recuentos de filas de Elegant y verificación de que todas llevan negocio_id = elegantId
        assertThat(tablasNode.path("servicio").size()).isEqualTo(4);
        assertThat(tablasNode.path("barbero").size()).isEqualTo(2);
        assertThat(tablasNode.path("jornada").size()).isEqualTo(24);
        assertThat(tablasNode.path("bloqueo").size()).isEqualTo(1);
        assertThat(tablasNode.path("cliente").size()).isEqualTo(6);
        assertThat(tablasNode.path("conversacion").size()).isEqualTo(1);
        assertThat(tablasNode.path("mensaje_whatsapp").size()).isEqualTo(1);
        assertThat(tablasNode.path("reserva").size()).isEqualTo(5);
        assertThat(tablasNode.path("auditoria_reserva").size()).isEqualTo(5);
        assertThat(tablasNode.path("notificacion").size()).isEqualTo(10);
        assertThat(tablasNode.path("membresia").size()).isEqualTo(5);
        assertThat(tablasNode.path("vinculo_cliente").size()).isEqualTo(5);
        assertThat(tablasNode.path("invitacion").size()).isEqualTo(1);
        assertThat(tablasNode.path("canal_whatsapp").size()).isEqualTo(1);
        assertThat(tablasNode.path("suscripcion").size()).isEqualTo(1);
        assertThat(tablasNode.path("pago_suscripcion").size()).isEqualTo(1);
        assertThat(tablasNode.path("auditoria_plataforma").size()).isEqualTo(1);

        for (String tabla : tablasEsperadas) {
            JsonNode arreglo = tablasNode.path(tabla);
            assertThat(arreglo.isArray()).as("arreglo en tabla %s", tabla).isTrue();
            for (JsonNode fila : arreglo) {
                assertThat(fila.path("negocio_id").asLong())
                        .as("negocio_id en tabla %s", tabla)
                        .isEqualTo(elegantId);
            }
        }

        // 6. Tipos de datos naturales: jsonb como objeto, bytea en Base64, timestamptz en ISO-8601 UTC
        assertThat(tablasNode.path("auditoria_reserva").get(0).path("datos_nuevos").isObject()).isTrue();
        String tokenHashBase64 = tablasNode.path("invitacion").get(0).path("token_hash").asString();
        assertThat(Base64.getDecoder().decode(tokenHashBase64)).hasSize(32);
        assertThat(tablasNode.path("reserva").get(0).path("inicio").asString()).endsWith("Z");

        // 7. Sin tablas transitorias, nonces, secretos de canal_whatsapp ni hashes de contraseña
        JsonNode canalElegant = tablasNode.path("canal_whatsapp").get(0);
        assertThat(canalElegant.path("token_cifrado").isNull()).isTrue();
        String secretoBase64Elegant = Base64.getEncoder()
                .encodeToString(SECRETO_CANAL_ELEGANT.getBytes(StandardCharsets.UTF_8));
        String secretoBase64Kusi = Base64.getEncoder()
                .encodeToString(SECRETO_CANAL_KUSI.getBytes(StandardCharsets.UTF_8));
        String nonceBase64Elegant = Base64.getEncoder().encodeToString(NONCE_ELEGANT);
        String nonceBase64Kusi = Base64.getEncoder().encodeToString(NONCE_KUSI);
        assertThat(cuerpo)
                .doesNotContain("operacion_pendiente")
                .doesNotContain("evento_whatsapp_entrante")
                .doesNotContain("turno_ia")
                .doesNotContain("llamada_ia")
                .doesNotContain("\"nonce\"")
                .doesNotContain(nonceBase64Elegant)
                .doesNotContain(nonceBase64Kusi)
                .doesNotContain("Turno IA Elegant (ficticio)")
                .doesNotContain(SECRETO_CANAL_ELEGANT)
                .doesNotContain(SECRETO_CANAL_KUSI)
                .doesNotContain(secretoBase64Elegant)
                .doesNotContain(secretoBase64Kusi)
                .doesNotContain("password_hash")
                .doesNotContain("passwordHash")
                .doesNotContain("$2a$")
                .doesNotContain("$2b$");
        for (String hash : jdbc.queryForList("SELECT password_hash FROM public.usuario WHERE password_hash IS NOT NULL", String.class)) {
            assertThat(cuerpo).doesNotContain(hash);
        }

        // 8. Ninguna fila ni dato exclusivo de Kusi aparece en la exportación de Elegant
        for (String prohibidoKusi : TEXTOS_EXCLUSIVOS_KUSI) {
            assertThat(cuerpo).doesNotContain(prohibidoKusi);
        }
        assertThat(cuerpo).doesNotContain("OP-KUSI-1").doesNotContain("invitado.kusi@ejemplo.test");

        // 9. usuariosReferenciados contiene exactamente los ids y correos referenciados en Elegant
        JsonNode usuariosRef = raiz.path("usuariosReferenciados");
        assertThat(usuariosRef.isArray()).isTrue();
        Set<String> correosRef = new TreeSet<>();
        for (JsonNode u : usuariosRef) {
            assertThat(u.properties()).hasSize(2);
            assertThat(u.path("id").isNumber()).isTrue();
            correosRef.add(u.path("correo").asString());
        }
        assertThat(correosRef)
                .contains(
                        "propietario.elegant@ejemplo.test",
                        "encargado.elegant@ejemplo.test",
                        "barbero1.elegant@ejemplo.test",
                        "barbero2.elegant@ejemplo.test",
                        "cliente1.elegant@ejemplo.test",
                        "cliente2.elegant@ejemplo.test",
                        "cliente3.elegant@ejemplo.test",
                        "cliente4.elegant@ejemplo.test",
                        DatosPilotoService.CORREO_VALERIA,
                        DatosPilotoService.CORREO_DIEGO,
                        CORREO_ADMIN)
                .noneMatch(c -> c.endsWith(".kusi@ejemplo.test"));
    }

    /**
     * Comprueba que un propietario, encargado, barbero o cliente de cualquier negocio recibe 403
     * {@code PROHIBIDO} al intentar exportar un negocio, que una petición sin sesión recibe 401
     * {@code NO_AUTENTICADO} y que un negocio inexistente devuelve 404 {@code NO_ENCONTRADO},
     * sin registrar auditoría en ninguno de esos rechazos.
     *
     * @param correoRolLocal cuenta sin rol de administración de plataforma
     * @throws Exception si falla la petición HTTP
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "propietario.elegant@ejemplo.test",
            "encargado.elegant@ejemplo.test",
            "barbero1.elegant@ejemplo.test",
            "cliente1.elegant@ejemplo.test",
            "propietario.kusi@ejemplo.test"
    })
    void exportar_conPropietarioOPersonalLocalOSinSesionONegocioInexistente_rechazaSinAuditar(
            String correoRolLocal) throws Exception {
        long auditoriasAntes = jdbc.queryForObject(
                "SELECT count(*) FROM public.auditoria_plataforma WHERE accion = 'EXPORTAR_NEGOCIO'", Long.class);

        Cookie sesionLocal = login(correoRolLocal);
        mvc.perform(get("/api/plataforma/negocios/" + elegantId + "/exportacion").cookie(sesionLocal))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));

        mvc.perform(get("/api/plataforma/negocios/" + elegantId + "/exportacion"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));

        Cookie sesionAdmin = login(CORREO_ADMIN);
        mvc.perform(get("/api/plataforma/negocios/999999/exportacion").cookie(sesionAdmin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM public.auditoria_plataforma WHERE accion = 'EXPORTAR_NEGOCIO'", Long.class))
                .isEqualTo(auditoriasAntes);
    }

    private void sembrarWhatsAppEIa(JdbcTemplate j, long negocioId, String sufijo, byte[] nonce) {
        j.queryForObject("SELECT set_config('app.negocio_id', ?, false)", String.class, Long.toString(negocioId));
        Timestamp ahora = Timestamp.from(reloj.instant());
        Timestamp masUnaHora = Timestamp.from(reloj.instant().plusSeconds(3600));
        Date hoy = Date.valueOf(TiempoNegocio.fechaLima(reloj.instant()));

        j.update("""
                INSERT INTO public.evento_whatsapp_entrante
                    (clave_idempotencia, tipo, phone_number_id, negocio_id, cuerpo, proximo_intento, recibido_en)
                VALUES (?, 'MENSAJE', ?, ?, '{}'::jsonb, ?, ?)
                """, "evt-" + sufijo, "20000-" + negocioId, negocioId, ahora, ahora);

        Long fichaId = j.queryForObject("""
                INSERT INTO public.cliente (nombre, wa_id, creado_en, actualizado_en)
                VALUES (?, '51999000164', ?, ?)
                RETURNING id
                """, Long.class, "Ficha WhatsApp " + sufijo + " (ficticia)", ahora, ahora);

        Long convId = j.queryForObject("""
                INSERT INTO public.conversacion (cliente_id, wa_id, creado_en, actualizado_en)
                VALUES (?, '51999000164', ?, ?)
                RETURNING id
                """, Long.class, fichaId, ahora, ahora);

        j.update("""
                INSERT INTO public.mensaje_whatsapp
                    (conversacion_id, direccion, origen, tipo, contenido, estado, proximo_intento, creado_en, actualizado_en)
                VALUES (?, 'SALIENTE', 'ASISTENTE', 'TEXTO', '{"texto":"Hola (ficticio)"}'::jsonb, 'PENDIENTE', ?, ?, ?)
                """, convId, ahora, ahora, ahora);

        j.update("""
                INSERT INTO public.operacion_pendiente
                    (conversacion_id, cliente_id, tipo, datos, nonce, expira_en, creado_en, actualizado_en)
                VALUES (?, ?, 'CREAR', '{}'::jsonb, ?, ?, ?, ?)
                """, convId, fichaId, nonce, masUnaHora, ahora, ahora);

        Long turnoId = j.queryForObject("""
                INSERT INTO public.turno_ia (conversacion_id, revision, texto, creado_en, actualizado_en)
                VALUES (?, 0, ?, ?, ?)
                RETURNING id
                """, Long.class, convId, "Turno IA " + sufijo + " (ficticio)", ahora, ahora);

        j.update("""
                INSERT INTO public.llamada_ia
                    (turno_id, numero, conversacion_id, dia, modelo, coste_reservado_micro_usd)
                VALUES (?, 1, ?, ?, 'ficticio', 1)
                """, turnoId, convId, hoy);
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

    private Connection conexionPropietario() throws SQLException {
        var entorno = sql.entorno();
        Connection c = DriverManager.getConnection(
                entorno.getRequiredProperty("spring.datasource.url"),
                entorno.getRequiredProperty("spring.flyway.user"),
                entorno.getRequiredProperty("spring.flyway.password"));
        if (!"barberturno_v2_test".equals(c.getCatalog())) {
            c.close();
            throw new IllegalStateException("Base de datos no autorizada para pruebas.");
        }
        return c;
    }
}
