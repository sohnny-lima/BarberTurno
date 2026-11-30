package pe.barberturno.platform.respaldo;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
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
import pe.barberturno.demo.DatosPilotoRunner;
import pe.barberturno.demo.DatosPilotoService;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración en PostgreSQL ({@code barberturno_v2_test}) para la restauración lógica
 * de un negocio ({@link RestauracionNegocioService} y {@link RestauracionNegocioRunner},
 * V2-DA-158, V2-DA-159, V2-DA-160).
 * Demuestra mediante huella SHA-256 de todas las filas ordenadas por clave primaria que restaurar
 * Barbería Elegant recupera exactamente su estado exportado y no modifica ni una sola fila de
 * Barbería Kusi ni de otros negocios.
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
class RestauracionNegocioIT {

    private static final String CLAVE = "ClavePilotoRestauracion32";
    private static final String CORREO_ADMIN = "plataforma.restauracion@ejemplo.test";

    @TempDir
    Path directorioTemporal;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ContextoNegocio contexto;

    @Autowired
    private EjecutorEnNegocio ejecutor;

    @Autowired
    private DirectorioNegocios directorio;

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

    @Autowired
    private RestauracionNegocioService restauracionService;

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

            j.update("""
                    INSERT INTO public.pago_suscripcion
                        (negocio_id, plan, meses, monto_centimos, moneda, periodo_inicio, periodo_fin, medio, referencia, registrado_por, registrado_en)
                    VALUES (?, 'PLUS', 1, 4000, 'PEN', ?, ?, 'YAPE', 'OP-REST-ELEGANT', ?, ?)
                    """, elegantId, ahora, finMes, adminPlataforma.getId(), ahora);
            j.update("""
                    INSERT INTO public.pago_suscripcion
                        (negocio_id, plan, meses, monto_centimos, moneda, periodo_inicio, periodo_fin, medio, referencia, registrado_por, registrado_en)
                    VALUES (?, 'PLUS', 2, 8000, 'PEN', ?, ?, 'PLIN', 'OP-REST-KUSI', ?, ?)
                    """, kusiId, ahora, finMes, adminPlataforma.getId(), ahora);
            j.update("""
                    INSERT INTO public.invitacion
                        (negocio_id, correo, rol, token_hash, estado, expira_en, invitada_por, creado_en, actualizado_en)
                    VALUES (?, 'invitado.elegant@ejemplo.test', 'BARBERO', ?, 'PENDIENTE', ?, ?, ?, ?)
                    """, elegantId, new byte[]{10, 20, 30, 40}, finMes, adminPlataforma.getId(), ahora, ahora);
            j.update("""
                    INSERT INTO public.invitacion
                        (negocio_id, correo, rol, token_hash, estado, expira_en, invitada_por, creado_en, actualizado_en)
                    VALUES (?, 'invitado.kusi@ejemplo.test', 'BARBERO', ?, 'PENDIENTE', ?, ?, ?, ?)
                    """, kusiId, new byte[]{50, 60, 70, 80}, finMes, adminPlataforma.getId(), ahora, ahora);
            j.update("""
                    INSERT INTO public.canal_whatsapp
                        (negocio_id, waba_id, phone_number_id, numero_visible, token_cifrado, estado, creado_en, actualizado_en)
                    VALUES (?, '100002', '200002', '+51999111002', ?, 'ACTIVO', ?, ?)
                    """, kusiId, "secreto-intacto-kusi".getBytes(StandardCharsets.UTF_8), ahora, ahora);
        }
    }

    @AfterEach
    void limpiarEscenario() {
        assertThat(contexto.delimitado()).isFalse();
        LimpiezaBaseDatos.limpiar(sql);
    }

    /**
     * Comprueba el ciclo completo de exportación, modificación/borrado de datos de Elegant
     * (reservas, servicios, una membresía, suscripción y fila de negocio) y restauración:
     * Elegant vuelve exactamente al estado de la exportación (misma huella SHA-256), la huella
     * SHA-256 de Kusi permanece idéntica antes y después, y restaurar dos veces seguidas es idempotente.
     *
     * @throws Exception si falla la exportación o la restauración
     */
    @Test
    void exportarModificarBorrarYRestaurar_recuperaElegantConMismaHuella_conservaHuellaDeKusi_yEsIdempotente()
            throws Exception {
        String huellaKusiAntes = huellaSha256(kusiId);
        Map<String, List<String>> filasKusiAntes = filasPorTabla(kusiId);
        String huellaInicialAntes = huellaSha256(1L);

        // 1. Exportar Elegant
        byte[] jsonExportado = descargarExportacion(elegantId);
        Path archivoRespaldo = directorioTemporal.resolve("negocio-elegant.json");
        Files.write(archivoRespaldo, jsonExportado);

        String huellaElegantExportada = huellaSha256(elegantId);
        Map<String, List<String>> filasElegantExportadas = filasPorTabla(elegantId);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);

        // 2. Modificar y borrar datos de Elegant (reservas, servicios, una membresía, negocio y suscripción)
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, elegantId);

            // Borrar notificaciones, auditorías y 3 reservas de Elegant, y alterar las restantes
            j.update("DELETE FROM public.notificacion WHERE negocio_id = ?", elegantId);
            j.update("DELETE FROM public.auditoria_reserva WHERE negocio_id = ?", elegantId);
            List<Long> reservasElegant = j.queryForList(
                    "SELECT id FROM public.reserva WHERE negocio_id = ? ORDER BY id", Long.class, elegantId);
            assertThat(reservasElegant).hasSize(5);
            for (int i = 0; i < 3; i++) {
                j.update("DELETE FROM public.reserva WHERE negocio_id = ? AND id = ?",
                        elegantId, reservasElegant.get(i));
            }
            j.update("UPDATE public.reserva SET estado = 'CANCELADA', version = 9 WHERE negocio_id = ?", elegantId);

            // Modificar servicios existentes, borrar uno sin reservas restantes e insertar uno nuevo
            j.update("UPDATE public.servicio SET precio = 99.90, nombre = nombre || ' Alterado' WHERE negocio_id = ?",
                    elegantId);
            j.update("""
                    DELETE FROM public.servicio s
                    WHERE s.negocio_id = ?
                      AND NOT EXISTS (SELECT 1 FROM public.reserva r WHERE r.negocio_id = s.negocio_id AND r.servicio_id = s.id)
                    """, elegantId);
            j.update("""
                    INSERT INTO public.servicio (negocio_id, nombre, descripcion, duracion_min, precio, creado_en, actualizado_en)
                    VALUES (?, 'Servicio intruso temporal', 'Temporal (ficticio)', 20, 10.00, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, elegantId);

            // Borrar una membresía de Elegant (encargado) y modificar otra
            j.update("""
                    DELETE FROM public.membresia
                    WHERE negocio_id = ? AND rol = 'ENCARGADO'
                    """, elegantId);

            // Modificar fila de negocio y suscripción de Elegant
            j.update("UPDATE public.negocio SET nombre = 'Elegant Dañado', horizonte_dias = 7 WHERE id = ?",
                    elegantId);
            j.update("UPDATE public.suscripcion SET plan = 'PLUS', cancelada = true WHERE negocio_id = ?",
                    elegantId);
        }

        // Comprobar que Elegant cambió y Kusi sigue intacto
        assertThat(huellaSha256(elegantId)).isNotEqualTo(huellaElegantExportada);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);

        // 3. Restaurar Elegant mediante RestauracionNegocioRunner
        var runner = new RestauracionNegocioRunner(restauracionService, archivoRespaldo.toString(), "elegant");
        runner.run(new DefaultApplicationArguments());

        // 4. Elegant vuelve exactamente al estado exportado y Kusi tiene huella idéntica
        assertThat(filasPorTabla(elegantId)).isEqualTo(filasElegantExportadas);
        assertThat(huellaSha256(elegantId)).isEqualTo(huellaElegantExportada);
        assertThat(filasPorTabla(kusiId)).isEqualTo(filasKusiAntes);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaSha256(1L)).isEqualTo(huellaInicialAntes);

        // 5. Restaurar dos veces seguidas es idempotente
        runner.run(new DefaultApplicationArguments());
        assertThat(filasPorTabla(elegantId)).isEqualTo(filasElegantExportadas);
        assertThat(huellaSha256(elegantId)).isEqualTo(huellaElegantExportada);
        assertThat(filasPorTabla(kusiId)).isEqualTo(filasKusiAntes);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que si {@code versionEsquema} del archivo no coincide con la versión actual de Flyway,
     * la restauración aborta sin realizar ningún cambio en Elegant ni en Kusi.
     *
     * @throws Exception si falla la lectura o serialización JSON
     */
    @Test
    void restaurar_conVersionDeEsquemaDistinta_abortaSinCambios() throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        ObjectNode documento = (ObjectNode) mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8));
        documento.put("versionEsquema", "999");

        Path archivoInvalido = directorioTemporal.resolve("version-distinta.json");
        Files.writeString(archivoInvalido, mapper.writeValueAsString(documento), StandardCharsets.UTF_8);

        String huellaElegantAntes = huellaSha256(elegantId);
        String huellaKusiAntes = huellaSha256(kusiId);

        assertThatThrownBy(() -> new RestauracionNegocioRunner(
                restauracionService, archivoInvalido.toString(), "elegant")
                .run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("versión de esquema");

        assertThat(huellaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que si falta algún usuario referenciado en la base de datos o su correo no coincide,
     * la restauración aborta listando la cuenta ausente sin crear cuentas ni modificar ningún negocio.
     *
     * @throws Exception si falla la lectura o serialización JSON
     */
    @Test
    void restaurar_conUsuarioReferenciadoAusenteOConCorreoDistinto_abortaSinCrearCuentasNiCambios()
            throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);

        // Caso 1: usuario con id inexistente
        ObjectNode docAusente = (ObjectNode) mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8));
        ArrayNode usuariosNode = (ArrayNode) docAusente.path("usuariosReferenciados");
        ObjectNode fantasma = usuariosNode.addObject();
        fantasma.put("id", 987654L);
        fantasma.put("correo", "ausente.ficticio@ejemplo.test");

        String huellaElegantAntes = huellaSha256(elegantId);
        String huellaKusiAntes = huellaSha256(kusiId);
        long totalUsuariosAntes = sql.queryForObject("SELECT count(*) FROM public.usuario", Long.class);

        assertThatThrownBy(() -> restauracionService.restaurar(docAusente, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("987654")
                .hasMessageContaining("ausente.ficticio@ejemplo.test");

        // Caso 2: usuario existente pero con correo distinto en el archivo
        ObjectNode docCorreoDistinto = (ObjectNode) mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8));
        ObjectNode primerUsuario = (ObjectNode) docCorreoDistinto.path("usuariosReferenciados").get(0);
        primerUsuario.put("correo", "correo.alterado@ejemplo.test");

        assertThatThrownBy(() -> restauracionService.restaurar(docCorreoDistinto, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("correo.alterado@ejemplo.test");

        assertThat(sql.queryForObject("SELECT count(*) FROM public.usuario", Long.class))
                .isEqualTo(totalUsuariosAntes);
        assertThat(huellaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que un {@code slug} de confirmación distinto al del archivo aborta sin cambios,
     * y que {@link RestauracionNegocioRunner} sin propiedades requeridas no produce ningún efecto.
     *
     * @throws Exception si falla la exportación o lectura
     */
    @Test
    void restaurar_conSlugDeConfirmacionDistintoOFaltante_abortaOSinEfectoSinCambios() throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        Path archivoRespaldo = directorioTemporal.resolve("elegant-slug.json");
        Files.write(archivoRespaldo, jsonExportado);

        String huellaElegantAntes = huellaSha256(elegantId);
        String huellaKusiAntes = huellaSha256(kusiId);

        assertThatThrownBy(() -> new RestauracionNegocioRunner(
                restauracionService, archivoRespaldo.toString(), "kusi")
                .run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("slug de confirmación");

        // Runner sin propiedades: sin efecto
        new RestauracionNegocioRunner(restauracionService, "", "elegant")
                .run(new DefaultApplicationArguments());
        new RestauracionNegocioRunner(restauracionService, archivoRespaldo.toString(), "   ")
                .run(new DefaultApplicationArguments());

        assertThat(huellaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que al restaurar un negocio borrado por completo (incluida su fila en {@code negocio}
     * y con un {@code canal_whatsapp} y conversaciones con mensajes pendientes), el disparador
     * {@code negocio_suscripcion_inicial} se sustituye por la suscripción exportada, el canal de
     * WhatsApp queda inactivo ({@code DESCONECTADO}) y sin secreto, y la huella de Kusi no cambia.
     *
     * @throws Exception si falla la exportación o restauración
     */
    @Test
    void restaurar_negocioBorradoYConCanalWhatsApp_recreaNegocioSustituyeSuscripcionDesconectaCanalYPreservaKusi()
            throws Exception {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            Timestamp ahora = Timestamp.from(reloj.instant());
            j.update("""
                    INSERT INTO public.canal_whatsapp
                        (negocio_id, waba_id, phone_number_id, numero_visible, token_cifrado, estado, creado_en, actualizado_en)
                    VALUES (?, '100001', '200001', '+51999111001', ?, 'ACTIVO', ?, ?)
                    """, elegantId, "secreto-elegant".getBytes(StandardCharsets.UTF_8), ahora, ahora);
            j.update("""
                    UPDATE public.suscripcion
                    SET plan = 'PLUS', modalidad = 'PAGADA',
                        periodo_fin = CURRENT_TIMESTAMP + interval '20 days', cancelada = true
                    WHERE negocio_id = ?
                    """, elegantId);
        }

        String huellaKusiAntes = huellaSha256(kusiId);
        byte[] jsonExportado = descargarExportacion(elegantId);

        // Borrar por completo Elegant (incluyendo su fila en negocio)
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, elegantId);
            for (String tabla : List.of(
                    "notificacion", "auditoria_reserva", "reserva", "bloqueo", "jornada",
                    "barbero", "servicio", "vinculo_cliente", "cliente", "membresia",
                    "invitacion", "canal_whatsapp", "pago_suscripcion", "suscripcion",
                    "auditoria_plataforma")) {
                j.update("DELETE FROM public.\"" + tabla + "\" WHERE negocio_id = ?", elegantId);
            }
            j.update("DELETE FROM public.negocio WHERE id = ?", elegantId);
        }
        assertThat(sql.queryForObject("SELECT count(*) FROM public.negocio WHERE id = ?", Long.class, elegantId))
                .isZero();

        restauracionService.restaurar(mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8)), "elegant");

        assertThat(sql.queryForObject("SELECT slug FROM public.negocio WHERE id = ?", String.class, elegantId))
                .isEqualTo("elegant");
        assertThat(sql.queryForMap("SELECT plan, modalidad, cancelada FROM public.suscripcion WHERE negocio_id = ?",
                elegantId))
                .containsEntry("plan", "PLUS")
                .containsEntry("modalidad", "PAGADA")
                .containsEntry("cancelada", true);
        assertThat(sql.queryForMap("SELECT estado, token_cifrado FROM public.canal_whatsapp WHERE negocio_id = ?",
                elegantId))
                .containsEntry("estado", "DESCONECTADO")
                .containsEntry("token_cifrado", null);
        assertThat(huellaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    private byte[] descargarExportacion(long negocioId) throws Exception {
        Cookie sesionAdmin = login(CORREO_ADMIN);
        MvcResult respuesta = mvc.perform(get("/api/plataforma/negocios/" + negocioId + "/exportacion")
                        .cookie(sesionAdmin))
                .andExpect(status().isOk())
                .andReturn();
        return respuesta.getResponse().getContentAsByteArray();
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

    private String huellaSha256(long negocioId) throws Exception {
        Map<String, List<String>> mapa = filasPorTabla(negocioId);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<String>> entrada : mapa.entrySet()) {
            sb.append(entrada.getKey()).append('=').append(entrada.getValue()).append('\n');
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    private Map<String, List<String>> filasPorTabla(long negocioId) throws SQLException {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, negocioId);
            Map<String, List<String>> resultado = new LinkedHashMap<>();
            resultado.put("negocio", j.queryForList(
                    "SELECT row_to_json(t)::text FROM public.negocio t WHERE id = ? ORDER BY id ASC",
                    String.class, negocioId));

            List<String> tablas = j.queryForList("""
                    SELECT c.table_name
                    FROM information_schema.columns c
                    JOIN information_schema.tables t
                      ON t.table_schema = c.table_schema AND t.table_name = c.table_name
                    WHERE c.table_schema = 'public'
                      AND c.column_name = 'negocio_id'
                      AND t.table_type = 'BASE TABLE'
                    ORDER BY c.table_name
                    """, String.class);

            for (String tabla : tablas) {
                String orden = ordenClavePrimaria(j, tabla);
                List<String> filas = j.queryForList(
                        "SELECT row_to_json(t)::text FROM public.\"" + tabla + "\" t WHERE negocio_id = ? ORDER BY " + orden,
                        String.class, negocioId);
                resultado.put(tabla, filas);
            }
            return resultado;
        }
    }

    private static String ordenClavePrimaria(JdbcTemplate j, String tabla) {
        List<String> pk = j.queryForList("""
                SELECT a.attname
                FROM pg_constraint f
                JOIN pg_class c ON c.oid = f.conrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN unnest(f.conkey) WITH ORDINALITY AS k(attnum, ord) ON true
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = k.attnum
                WHERE n.nspname = 'public' AND c.relname = ? AND f.contype = 'p'
                ORDER BY k.ord
                """, String.class, tabla);
        List<String> columnas = pk.isEmpty()
                ? j.queryForList("""
                        SELECT column_name
                        FROM information_schema.columns
                        WHERE table_schema = 'public' AND table_name = ?
                        ORDER BY ordinal_position
                        """, String.class, tabla)
                : pk;
        List<String> partes = new ArrayList<>(columnas.size());
        for (String col : columnas) {
            partes.add("\"" + col + "\" ASC");
        }
        return String.join(", ", partes);
    }

    private static void fijarContexto(JdbcTemplate j, long negocioId) {
        j.queryForObject("SELECT set_config('app.negocio_id', ?, false)", String.class, Long.toString(negocioId));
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
