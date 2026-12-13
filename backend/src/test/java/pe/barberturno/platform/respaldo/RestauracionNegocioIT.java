package pe.barberturno.platform.respaldo;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.context.annotation.Profile;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.barberturno.common.config.ConfiguracionProgramador;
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
import pe.barberturno.whatsapp.ConfiguracionWhatsApp;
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
 * V2-DA-158, V2-DA-159, V2-DA-160, V2-DA-161, V2-DA-162, V2-DA-163).
 * Demuestra mediante huella SHA-256 de todas las filas ordenadas por clave primaria y de la huella
 * global de plataforma y otros negocios que restaurar Barbería Elegant recupera exactamente su
 * estado exportado, vacía sus tablas transitorias excluidas sin tocar las de Barbería Kusi, no
 * altera secuencias y revierte por completo cualquier fallo a mitad de la transacción.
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
    private static final byte[] NONCE_ELEGANT = "nonce-rest-el-16".getBytes(StandardCharsets.UTF_8);
    private static final byte[] NONCE_KUSI = "nonce-rest-ku-16".getBytes(StandardCharsets.UTF_8);

    private static final Set<String> TABLAS_TRANSITORIAS_EXCLUIDAS = Set.of(
            "evento_whatsapp_entrante",
            "llamada_ia",
            "operacion_pendiente",
            "turno_ia");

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
     * Comprueba el ciclo completo de exportación, modificación/borrado de datos de Elegant
     * (reservas, servicios, membresía, conversación, mensaje, suscripción y fila de negocio) y
     * restauración mediante {@link RestauracionNegocioRunner}: Elegant recupera exactamente la
     * huella SHA-256 de sus tablas exportables (incluyendo {@code conversacion} y
     * {@code mensaje_whatsapp}), sus 4 tablas transitorias ({@code operacion_pendiente},
     * {@code evento_whatsapp_entrante}, {@code turno_ia} y {@code llamada_ia}) quedan vacías,
     * las de Kusi permanecen intactas, la huella global de todos los demás negocios y tablas de
     * plataforma no cambia, el runner cierra su contexto con código {@code 0} y restaurar dos
     * veces seguidas es idempotente sin alterar secuencias.
     *
     * @throws Exception si falla la exportación o la restauración
     */
    @Test
    void exportarModificarBorrarYRestaurar_recuperaElegantConMismaHuella_limpiaTransitorias_conservaHuellaGlobalYDeKusi_yEsIdempotente()
            throws Exception {
        // V123: las columnas y la FK nueva deben viajar por el mecanismo genérico.
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, elegantId);
            j.update("UPDATE negocio SET whatsapp_publico='999111222' WHERE id=?", elegantId);
            j.update("UPDATE cliente SET nota_equipo='Prefiere tijera', nota_actualizada_en=?, nota_actualizada_por=? WHERE negocio_id=?",
                    Timestamp.from(reloj.instant()), adminPlataforma.getId(), elegantId);
        }
        for (String transitoria : TABLAS_TRANSITORIAS_EXCLUIDAS) {
            assertThat(contarFilasNegocio(elegantId, transitoria)).as("semilla Elegant %s", transitoria).isOne();
            assertThat(contarFilasNegocio(kusiId, transitoria)).as("semilla Kusi %s", transitoria).isOne();
        }
        assertThat(contarFilasNegocio(elegantId, "conversacion")).isOne();
        assertThat(contarFilasNegocio(elegantId, "mensaje_whatsapp")).isOne();

        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        Map<String, List<String>> filasKusiAntes = filasPorTabla(kusiId, true);
        Map<String, List<String>> estadoGlobalAntes = estadoGlobalExcepto(elegantId);
        String huellaGlobalAntes = huellaGlobalExceptoSha256(elegantId);

        // 1. Exportar Elegant
        byte[] jsonExportado = descargarExportacion(elegantId);
        String contenidoV123 = new String(jsonExportado, StandardCharsets.UTF_8);
        assertThat(contenidoV123).contains("whatsapp_publico", "999111222", "nota_equipo", "Prefiere tijera",
                "nota_actualizada_en", "nota_actualizada_por");
        Path archivoRespaldo = directorioTemporal.resolve("negocio-elegant.json");
        Files.write(archivoRespaldo, jsonExportado);

        String huellaElegantExportada = huellaExportableSha256(elegantId);
        Map<String, List<String>> filasElegantExportadas = filasPorTabla(elegantId, false);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);

        // 2. Modificar y borrar datos de Elegant
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, elegantId);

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

            j.update("DELETE FROM public.membresia WHERE negocio_id = ? AND rol = 'ENCARGADO'", elegantId);
            j.update("UPDATE public.conversacion SET actualizado_en = actualizado_en + interval '1 day' WHERE negocio_id = ?", elegantId);
            j.update("UPDATE public.negocio SET nombre = 'Elegant Dañado', horizonte_dias = 7 WHERE id = ?",
                    elegantId);
            j.update("UPDATE public.suscripcion SET plan = 'PLUS', cancelada = true WHERE negocio_id = ?",
                    elegantId);
        }

        assertThat(huellaExportableSha256(elegantId)).isNotEqualTo(huellaElegantExportada);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);

        Map<String, Long> secuenciasAntesRestaurar = estadoSecuencias();

        // 3. Restaurar Elegant mediante RestauracionNegocioRunner con cierre de contexto
        GenericApplicationContext ctxRunner = new GenericApplicationContext();
        ctxRunner.refresh();
        RunnerCapturador runner = new RunnerCapturador(
                restauracionService, ctxRunner, archivoRespaldo.toString(), "elegant");
        runner.run(new DefaultApplicationArguments());

        assertThat(runner.codigoSalida()).isZero();
        assertThat(ctxRunner.isActive()).isFalse();

        // 4. Elegant vuelve exactamente al estado exportado, vacía transitorias y conserva Kusi y huella global
        assertThat(filasPorTabla(elegantId, false)).isEqualTo(filasElegantExportadas);
        assertThat(huellaExportableSha256(elegantId)).isEqualTo(huellaElegantExportada);
        assertThat(contarFilasNegocio(elegantId, "conversacion")).isOne();
        assertThat(contarFilasNegocio(elegantId, "mensaje_whatsapp")).isOne();
        for (String transitoria : TABLAS_TRANSITORIAS_EXCLUIDAS) {
            assertThat(contarFilasNegocio(elegantId, transitoria))
                    .as("tabla transitoria vaciada en Elegant: %s", transitoria)
                    .isZero();
            assertThat(contarFilasNegocio(kusiId, transitoria))
                    .as("tabla transitoria intacta en Kusi: %s", transitoria)
                    .isOne();
        }
        assertThat(filasPorTabla(kusiId, true)).isEqualTo(filasKusiAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(estadoGlobalExcepto(elegantId)).isEqualTo(estadoGlobalAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntesRestaurar);

        // 5. Restaurar una segunda vez es completamente idempotente
        String huellaCompletaElegantTrasPrimera = huellaCompletaSha256(elegantId);
        GenericApplicationContext ctxRunner2 = new GenericApplicationContext();
        ctxRunner2.refresh();
        RunnerCapturador runner2 = new RunnerCapturador(
                restauracionService, ctxRunner2, archivoRespaldo.toString(), "elegant");
        runner2.run(new DefaultApplicationArguments());

        assertThat(runner2.codigoSalida()).isZero();
        assertThat(ctxRunner2.isActive()).isFalse();
        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaCompletaElegantTrasPrimera);
        assertThat(huellaExportableSha256(elegantId)).isEqualTo(huellaElegantExportada);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntesRestaurar);
    }

    /**
     * Comprueba que un archivo manipulado con un {@code id} mayor que el {@code last_value} actual
     * de su secuencia en {@code pg_sequences} aborta antes del primer cambio con el mensaje
     * «el archivo no procede de esta base» y no modifica ningún dato ni ninguna secuencia (179-A1).
     *
     * @throws Exception si falla la exportación o la lectura
     */
    @Test
    void restaurar_conIdMayorQueSecuencia_abortaSinCambiarDatosNiSecuencias() throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        ObjectNode documento = (ObjectNode) mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8));

        Map<String, Long> secuenciasAntes = estadoSecuencias();
        long ultimoPagoSeq = secuenciasAntes.get("pago_suscripcion_id_seq");
        ObjectNode pagoNode = (ObjectNode) documento.path("tablas").path("pago_suscripcion").get(0);
        pagoNode.put("id", ultimoPagoSeq + 50_000L);

        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        String huellaGlobalAntes = huellaGlobalExceptoSha256(elegantId);

        assertThatThrownBy(() -> restauracionService.restaurar(documento, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pago_suscripcion")
                .hasMessageContaining("el archivo no procede de esta base");

        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
    }

    /**
     * Comprueba que si a {@code tablas} le falta una tabla exportable (como {@code pago_suscripcion}),
     * contiene una tabla excluida o desconocida, o el valor de una tabla no es un arreglo JSON,
     * la restauración aborta antes del primer cambio y no borra el histórico (179-A3, V2-DA-162).
     *
     * @throws Exception si falla la exportación o la lectura
     */
    @Test
    void restaurar_conTablaFaltanteSobranteOTipoIncorrecto_abortaSinBorrarHistoricoNiCambiarDatos()
            throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        String jsonTexto = new String(jsonExportado, StandardCharsets.UTF_8);

        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        String huellaGlobalAntes = huellaGlobalExceptoSha256(elegantId);
        Map<String, Long> secuenciasAntes = estadoSecuencias();
        long pagosAntes = contarFilasNegocio(elegantId, "pago_suscripcion");
        assertThat(pagosAntes).isPositive();

        // Caso 1: falta pago_suscripcion
        ObjectNode docSinPagos = (ObjectNode) mapper.readTree(jsonTexto);
        ((ObjectNode) docSinPagos.path("tablas")).remove("pago_suscripcion");
        assertThatThrownBy(() -> restauracionService.restaurar(docSinPagos, "elegant"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pago_suscripcion");
        assertThat(contarFilasNegocio(elegantId, "pago_suscripcion")).isEqualTo(pagosAntes);

        // Caso 2: sobra una tabla transitoria excluida (operacion_pendiente)
        ObjectNode docConExcluida = (ObjectNode) mapper.readTree(jsonTexto);
        ((ObjectNode) docConExcluida.path("tablas")).putArray("operacion_pendiente");
        assertThatThrownBy(() -> restauracionService.restaurar(docConExcluida, "elegant"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("operacion_pendiente");

        // Caso 3: tipo incorrecto (objeto en lugar de arreglo)
        ObjectNode docTipoIncorrecto = (ObjectNode) mapper.readTree(jsonTexto);
        ((ObjectNode) docTipoIncorrecto.path("tablas")).putObject("pago_suscripcion");
        assertThatThrownBy(() -> restauracionService.restaurar(docTipoIncorrecto, "elegant"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pago_suscripcion");

        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
    }

    /**
     * Fuerza un fallo a mitad de la restauración mediante una fila que viola una restricción
     * {@code CHECK} en {@code auditoria_reserva} (una de las últimas tablas en el orden topológico
     * de inserción, tras haberse ejecutado todos los borrados e inserciones previas) y verifica que
     * la transacción se revierte íntegramente: Elegant (incluidas sus tablas transitorias), Kusi,
     * la huella global y todas las secuencias quedan exactamente como antes (179-A6).
     *
     * @throws Exception si falla la exportación o la lectura
     */
    @Test
    void restaurar_conFalloAMitadPorViolacionDeCheckEnTablaTardia_revierteTodoSinCambiarHuellasNiSecuencias()
            throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        ObjectNode documento = (ObjectNode) mapper.readTree(new String(jsonExportado, StandardCharsets.UTF_8));

        ArrayNode auditoriasReserva = (ArrayNode) documento.path("tablas").path("auditoria_reserva");
        assertThat(auditoriasReserva.size()).isPositive();
        ObjectNode ultimaFila = (ObjectNode) auditoriasReserva.get(auditoriasReserva.size() - 1);
        ultimaFila.put("accion", "ACCION_INVALIDA_CHECK");

        Map<String, List<String>> filasElegantAntes = filasPorTabla(elegantId, true);
        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        String huellaGlobalAntes = huellaGlobalExceptoSha256(elegantId);
        Map<String, Long> secuenciasAntes = estadoSecuencias();

        assertThatThrownBy(() -> restauracionService.restaurar(documento, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fallo al restaurar el negocio 'elegant'");

        assertThat(filasPorTabla(elegantId, true)).isEqualTo(filasElegantAntes);
        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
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

        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        Map<String, Long> secuenciasAntes = estadoSecuencias();

        assertThatThrownBy(() -> restauracionService.restaurar(documento, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("versión de esquema");

        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
    }

    /**
     * Comprueba que si {@code usuariosReferenciados} está vacío, está incompleto respecto a las
     * claves foráneas a {@code usuario} presentes en las filas del archivo, contiene un usuario
     * inexistente o un correo distinto al de la base, la restauración aborta sin crear cuentas
     * ni modificar ningún negocio (179-A5).
     *
     * @throws Exception si falla la lectura o serialización JSON
     */
    @Test
    void restaurar_conUsuariosReferenciadosVaciosIncompletosAusentesOConCorreoDistinto_abortaSinCrearCuentasNiCambios()
            throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        String jsonTexto = new String(jsonExportado, StandardCharsets.UTF_8);

        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        Map<String, Long> secuenciasAntes = estadoSecuencias();
        long totalUsuariosAntes = sql.queryForObject("SELECT count(*) FROM public.usuario", Long.class);

        // Caso 1: lista usuariosReferenciados vaciada
        ObjectNode docListaVacia = (ObjectNode) mapper.readTree(jsonTexto);
        ((ArrayNode) docListaVacia.path("usuariosReferenciados")).removeAll();
        assertThatThrownBy(() -> restauracionService.restaurar(docListaVacia, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("usuariosReferenciados");

        // Caso 2: lista usuariosReferenciados incompleta (falta un usuario referenciado en las tablas)
        ObjectNode docIncompleto = (ObjectNode) mapper.readTree(jsonTexto);
        ArrayNode listaIncompleta = (ArrayNode) docIncompleto.path("usuariosReferenciados");
        long idEliminado = listaIncompleta.get(0).path("id").asLong();
        listaIncompleta.remove(0);
        assertThatThrownBy(() -> restauracionService.restaurar(docIncompleto, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("id=" + idEliminado);

        // Caso 3: usuario con id inexistente en la base
        ObjectNode docAusente = (ObjectNode) mapper.readTree(jsonTexto);
        ArrayNode usuariosNode = (ArrayNode) docAusente.path("usuariosReferenciados");
        ObjectNode fantasma = usuariosNode.addObject();
        fantasma.put("id", 987654L);
        fantasma.put("correo", "ausente.ficticio@ejemplo.test");
        assertThatThrownBy(() -> restauracionService.restaurar(docAusente, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("987654")
                .hasMessageContaining("ausente.ficticio@ejemplo.test");

        // Caso 4: usuario existente pero con correo distinto en el archivo
        ObjectNode docCorreoDistinto = (ObjectNode) mapper.readTree(jsonTexto);
        ObjectNode primerUsuario = (ObjectNode) docCorreoDistinto.path("usuariosReferenciados").get(0);
        primerUsuario.put("correo", "correo.alterado@ejemplo.test");
        assertThatThrownBy(() -> restauracionService.restaurar(docCorreoDistinto, "elegant"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("correo.alterado@ejemplo.test");

        assertThat(sql.queryForObject("SELECT count(*) FROM public.usuario", Long.class))
                .isEqualTo(totalUsuariosAntes);
        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
    }

    /**
     * Comprueba que un {@code slug} de confirmación distinto al del archivo hace que
     * {@link RestauracionNegocioRunner} cierre el contexto con código de salida {@code 1} sin
     * cambios en la base de datos, que sin propiedades requeridas no produce efecto ni cierra el
     * contexto, y que {@link ConfiguracionProgramador} aísla {@code @EnableScheduling} bajo
     * {@code @Profile("!restauracion")} (179-A4, V2-DA-163).
     *
     * @throws Exception si falla la exportación o lectura
     */
    @Test
    void restaurar_conSlugDeConfirmacionDistintoOFaltante_cierraConCodigoUnoOSinEfectoYVerificaAislamientoDeProgramador()
            throws Exception {
        byte[] jsonExportado = descargarExportacion(elegantId);
        Path archivoRespaldo = directorioTemporal.resolve("elegant-slug.json");
        Files.write(archivoRespaldo, jsonExportado);

        String huellaElegantAntes = huellaCompletaSha256(elegantId);
        String huellaKusiAntes = huellaCompletaSha256(kusiId);

        // 1. Slug de confirmación distinto: servicio lanza IllegalArgumentException y runner sale con código 1
        assertThatThrownBy(() -> restauracionService.restaurar(archivoRespaldo, "kusi"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("slug de confirmación");

        GenericApplicationContext ctxFallo = new GenericApplicationContext();
        ctxFallo.refresh();
        RunnerCapturador runnerFallo = new RunnerCapturador(
                restauracionService, ctxFallo, archivoRespaldo.toString(), "kusi");
        runnerFallo.run(new DefaultApplicationArguments());
        assertThat(runnerFallo.codigoSalida()).isOne();
        assertThat(ctxFallo.isActive()).isFalse();

        // 2. Runner sin propiedades requeridas: sin efecto y sin cerrar el contexto
        GenericApplicationContext ctxSinPropiedades = new GenericApplicationContext();
        ctxSinPropiedades.refresh();
        RunnerCapturador runnerSinArchivo = new RunnerCapturador(
                restauracionService, ctxSinPropiedades, "", "elegant");
        runnerSinArchivo.run(new DefaultApplicationArguments());
        assertThat(runnerSinArchivo.codigoSalida()).isEqualTo(-1);
        assertThat(ctxSinPropiedades.isActive()).isTrue();

        RunnerCapturador runnerSinSlug = new RunnerCapturador(
                restauracionService, ctxSinPropiedades, archivoRespaldo.toString(), "   ");
        runnerSinSlug.run(new DefaultApplicationArguments());
        assertThat(runnerSinSlug.codigoSalida()).isEqualTo(-1);
        assertThat(ctxSinPropiedades.isActive()).isTrue();
        ctxSinPropiedades.close();

        // 3. Aislamiento de @EnableScheduling fuera del perfil restauracion (V2-DA-163)
        assertThat(ConfiguracionWhatsApp.class.isAnnotationPresent(EnableScheduling.class)).isFalse();
        assertThat(ConfiguracionProgramador.class.isAnnotationPresent(EnableScheduling.class)).isTrue();
        Profile perfilProgramador = ConfiguracionProgramador.class.getAnnotation(Profile.class);
        assertThat(perfilProgramador).isNotNull();
        assertThat(perfilProgramador.value()).containsExactly("!restauracion");

        assertThat(huellaCompletaSha256(elegantId)).isEqualTo(huellaElegantAntes);
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
    }

    /**
     * Comprueba que al restaurar un negocio borrado por completo (incluida su fila en {@code negocio}
     * y con un {@code canal_whatsapp} y conversaciones con mensajes pendientes), el disparador
     * {@code negocio_suscripcion_inicial} se sustituye por la suscripción exportada, el canal de
     * WhatsApp queda inactivo ({@code DESCONECTADO}) y sin secreto, las tablas transitorias quedan
     * vacías, y la huella de Kusi y las secuencias no cambian.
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

        String huellaKusiAntes = huellaCompletaSha256(kusiId);
        String huellaGlobalAntes = huellaGlobalExceptoSha256(elegantId);
        byte[] jsonExportado = descargarExportacion(elegantId);
        Map<String, Long> secuenciasAntes = estadoSecuencias();

        // Borrar por completo Elegant (incluyendo su fila en negocio)
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, elegantId);
            j.update("UPDATE public.cliente SET anonimizada_en = CURRENT_TIMESTAMP WHERE negocio_id = ?", elegantId);
            j.update("""
                    UPDATE public.mensaje_whatsapp
                    SET estado = 'FALLIDO', error_codigo = 'MENSAJE_CADUCADO', actualizado_en = CURRENT_TIMESTAMP
                    WHERE negocio_id = ? AND estado = 'PENDIENTE'
                    """, elegantId);
            j.update("""
                    UPDATE public.turno_ia
                    SET estado = 'DESCARTADO', texto = NULL, reclamado_hasta = NULL, actualizado_en = CURRENT_TIMESTAMP
                    WHERE negocio_id = ? AND estado = 'PENDIENTE'
                    """, elegantId);
            j.update("""
                    UPDATE public.operacion_pendiente
                    SET estado = 'ANULADA', actualizado_en = CURRENT_TIMESTAMP
                    WHERE negocio_id = ? AND estado = 'VIGENTE'
                    """, elegantId);
            for (String tabla : List.of(
                    "llamada_ia", "turno_ia", "operacion_pendiente", "mensaje_whatsapp", "conversacion",
                    "evento_whatsapp_entrante", "uso_ia", "codigo_vinculo_whatsapp",
                    "vinculo_whatsapp_profesional", "notificacion", "auditoria_reserva", "reserva",
                    "bloqueo", "jornada", "barbero", "servicio", "vinculo_cliente", "cliente",
                    "membresia", "invitacion", "canal_whatsapp", "pago_suscripcion", "suscripcion",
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
        assertThat(contarFilasNegocio(elegantId, "conversacion")).isOne();
        assertThat(contarFilasNegocio(elegantId, "mensaje_whatsapp")).isOne();
        for (String transitoria : TABLAS_TRANSITORIAS_EXCLUIDAS) {
            assertThat(contarFilasNegocio(elegantId, transitoria)).isZero();
        }
        assertThat(huellaCompletaSha256(kusiId)).isEqualTo(huellaKusiAntes);
        assertThat(huellaGlobalExceptoSha256(elegantId)).isEqualTo(huellaGlobalAntes);
        assertThat(estadoSecuencias()).isEqualTo(secuenciasAntes);
    }

    private void sembrarWhatsAppEIa(JdbcTemplate j, long negocioId, String sufijo, byte[] nonce) {
        fijarContexto(j, negocioId);
        Timestamp ahora = Timestamp.from(reloj.instant());
        Timestamp masUnaHora = Timestamp.from(reloj.instant().plusSeconds(3600));
        Date hoy = Date.valueOf(TiempoNegocio.fechaLima(reloj.instant()));

        j.update("""
                INSERT INTO public.evento_whatsapp_entrante
                    (clave_idempotencia, tipo, phone_number_id, negocio_id, cuerpo, proximo_intento, recibido_en)
                VALUES (?, 'MENSAJE', ?, ?, '{}'::jsonb, ?, ?)
                """, "evt-rest-" + sufijo, "30000-" + negocioId, negocioId, ahora, ahora);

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
                VALUES (?, 'SALIENTE', 'ASISTENTE', 'TEXTO', '{"texto":"Confirmación (ficticio)"}'::jsonb, 'PENDIENTE', ?, ?, ?)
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

        j.update("INSERT INTO public.uso_ia (dia) VALUES (?)", hoy);

        Long barberoId = j.queryForObject(
                "SELECT id FROM public.barbero WHERE negocio_id = ? ORDER BY id LIMIT 1", Long.class, negocioId);
        j.update("""
                INSERT INTO public.codigo_vinculo_whatsapp (barbero_id, codigo_hash, caduca_en, creado_en)
                VALUES (?, ?, ?, ?)
                """, barberoId, String.format("%064d", negocioId), masUnaHora, ahora);
        j.update("""
                INSERT INTO public.vinculo_whatsapp_profesional (barbero_id, wa_id, creado_en)
                VALUES (?, ?, ?)
                """, barberoId, "51999000" + negocioId, ahora);

        j.update("INSERT INTO public.barbero_foto (barbero_id, contenido, actualizado_en) VALUES (?, ?, ?)",
                barberoId, new byte[] {(byte) 0xFF, (byte) 0xD8, 0, (byte) negocioId}, ahora);
        j.update("UPDATE public.barbero SET foto_version = '0123456789abcdef' WHERE id = ?", barberoId);
    }

    private long contarFilasNegocio(long negocioId, String tabla) throws SQLException {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, negocioId);
            return j.queryForObject(
                    "SELECT count(*) FROM public.\"" + tabla + "\" WHERE negocio_id = ?", Long.class, negocioId);
        }
    }

    private Map<String, Long> estadoSecuencias() throws SQLException {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            Map<String, Long> resultado = new LinkedHashMap<>();
            j.query("""
                    SELECT sequencename, last_value
                    FROM pg_sequences
                    WHERE schemaname = 'public'
                    ORDER BY sequencename
                    """, rs -> {
                long val = rs.getLong("last_value");
                resultado.put(rs.getString("sequencename"), rs.wasNull() ? null : val);
            });
            return resultado;
        }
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

    private String huellaCompletaSha256(long negocioId) throws Exception {
        return calcularSha256(filasPorTabla(negocioId, true));
    }

    private String huellaExportableSha256(long negocioId) throws Exception {
        return calcularSha256(filasPorTabla(negocioId, false));
    }

    private String huellaGlobalExceptoSha256(long negocioExcluidoId) throws Exception {
        return calcularSha256(estadoGlobalExcepto(negocioExcluidoId));
    }

    private static String calcularSha256(Map<String, List<String>> mapa) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<String>> entrada : mapa.entrySet()) {
            sb.append(entrada.getKey()).append('=').append(entrada.getValue()).append('\n');
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    private Map<String, List<String>> estadoGlobalExcepto(long negocioExcluidoId) throws SQLException {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            Map<String, List<String>> resultado = new LinkedHashMap<>();
            resultado.put("global:usuario", j.queryForList(
                    "SELECT row_to_json(t)::text FROM public.usuario t ORDER BY id ASC", String.class));
            resultado.put("global:flyway_schema_history", j.queryForList(
                    "SELECT row_to_json(t)::text FROM public.flyway_schema_history t ORDER BY installed_rank ASC",
                    String.class));
            resultado.put("global:negocio", j.queryForList(
                    "SELECT row_to_json(t)::text FROM public.negocio t WHERE id <> ? ORDER BY id ASC",
                    String.class, negocioExcluidoId));

            List<Long> otrosNegocios = j.queryForList(
                    "SELECT id FROM public.negocio WHERE id <> ? ORDER BY id ASC", Long.class, negocioExcluidoId);
            List<String> tablas = descubrirTablasConNegocioId(j);

            for (Long otroId : otrosNegocios) {
                fijarContexto(j, otroId);
                for (String tabla : tablas) {
                    String orden = ordenClavePrimaria(j, tabla);
                    List<String> filas = j.queryForList(
                            "SELECT row_to_json(t)::text FROM public.\"" + tabla + "\" t WHERE negocio_id = ? ORDER BY " + orden,
                            String.class, otroId);
                    resultado.put("negocio:" + otroId + ":" + tabla, filas);
                }
            }
            return resultado;
        }
    }

    private Map<String, List<String>> filasPorTabla(long negocioId, boolean incluirTransitorias) throws SQLException {
        try (Connection con = conexionPropietario()) {
            JdbcTemplate j = new JdbcTemplate(new SingleConnectionDataSource(con, true));
            fijarContexto(j, negocioId);
            Map<String, List<String>> resultado = new LinkedHashMap<>();
            resultado.put("negocio", j.queryForList(
                    "SELECT row_to_json(t)::text FROM public.negocio t WHERE id = ? ORDER BY id ASC",
                    String.class, negocioId));

            for (String tabla : descubrirTablasConNegocioId(j)) {
                if (!incluirTransitorias && TABLAS_TRANSITORIAS_EXCLUIDAS.contains(tabla)) {
                    continue;
                }
                String orden = ordenClavePrimaria(j, tabla);
                List<String> filas = j.queryForList(
                        "SELECT row_to_json(t)::text FROM public.\"" + tabla + "\" t WHERE negocio_id = ? ORDER BY " + orden,
                        String.class, negocioId);
                resultado.put(tabla, filas);
            }
            return resultado;
        }
    }

    private static List<String> descubrirTablasConNegocioId(JdbcTemplate j) {
        return j.queryForList("""
                SELECT c.table_name
                FROM information_schema.columns c
                JOIN information_schema.tables t
                  ON t.table_schema = c.table_schema AND t.table_name = c.table_name
                WHERE c.table_schema = 'public'
                  AND c.column_name = 'negocio_id'
                  AND t.table_type = 'BASE TABLE'
                ORDER BY c.table_name
                """, String.class);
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

    private static final class RunnerCapturador extends RestauracionNegocioRunner {

        private final AtomicInteger codigoSalida = new AtomicInteger(-1);

        RunnerCapturador(RestauracionNegocioService servicio,
                GenericApplicationContext contexto,
                String archivo,
                String confirmarSlug) {
            super(servicio, contexto, archivo, confirmarSlug);
        }

        @Override
        protected void terminarProceso(int codigo) {
            codigoSalida.set(codigo);
        }

        int codigoSalida() {
            return codigoSalida.get();
        }
    }
}
