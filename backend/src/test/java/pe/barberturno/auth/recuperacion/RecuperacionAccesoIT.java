package pe.barberturno.auth.recuperacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

@SpringBootTest(properties = {
        "barberturno.admin.correo=", "barberturno.admin.password=", "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false"})
@AutoConfigureMockMvc(print = org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@Import(RelojAjustable.Configuracion.class)
class RecuperacionAccesoIT {
    private static final String CORREO = "cliente@ejemplo.test";
    private static final String PASSWORD = "ClaveCliente123";
    private static final Path BUZON = Path.of(System.getProperty("java.io.tmpdir"),
            "barberturno-c015-" + UUID.randomUUID());

    @DynamicPropertySource
    static void registrarBuzon(DynamicPropertyRegistry registro) {
        registro.add("barberturno.correo.buzon-local", BUZON::toString);
        registro.add("barberturno.correo.url-publica", () -> "http://localhost:8081");
        registro.add("spring.mail.host", () -> "");
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcNegocioPruebas jdbc;
    @Autowired JsonMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired RecuperacionAccesoRepository recuperaciones;
    @Autowired RecuperacionAccesoService servicio;
    @Autowired PasswordEncoder passwords;
    @Autowired RelojAjustable reloj;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired @Qualifier("recuperacionExecutor") ThreadPoolTaskExecutor recuperacionExecutor;
    @Autowired @Qualifier("recuperacionSolicitudesExecutor") ThreadPoolTaskExecutor solicitudesExecutor;

    @BeforeEach
    void preparar() throws Exception {
        LimpiezaBaseDatos.limpiar(jdbc);
        reloj.reiniciar();
        limpiarBuzon();
        Files.createDirectories(BUZON);
    }

    @AfterEach
    void limpiar() throws Exception {
        LimpiezaBaseDatos.limpiar(jdbc);
        limpiarBuzon();
    }

    @AfterAll
    static void eliminarBuzonTemporal() throws Exception {
        Files.deleteIfExists(BUZON);
    }

    @Test
    void solicitar_responde202IgualParaCuentaInexistenteEInactiva_soloEnviaActiva() throws Exception {
        crear(CORREO, PASSWORD);
        var activa = solicitar(CORREO, "host-atacante.ejemplo.test");
        activa.andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        esperarArchivos(1);
        String cuerpoActivo = activa.andReturn().getResponse().getContentAsString();
        var inexistente = solicitar("ausente@ejemplo.test", null);
        inexistente.andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        assertThat(inexistente.andReturn().getResponse().getContentAsString()).isEqualTo(cuerpoActivo);
        assertThat(archivosBuzon()).hasSize(1);
        assertThat(contenidoBuzon()).contains("http://localhost:8081/restablecer#")
                .doesNotContain("host-atacante.ejemplo.test");

        Usuario inactivo = crear("inactivo@ejemplo.test", PASSWORD);
        inactivo.desactivar(reloj.instant());
        usuarios.saveAndFlush(inactivo);
        solicitar("inactivo@ejemplo.test", null)
                .andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        esperarEjecutorRecuperacion();
        assertThat(archivosBuzon()).hasSize(1);
    }

    @Test
    void solicitar_publicaCorreoSoloDespuesDelCommit_yGuardaSoloSha256() throws Exception {
        Usuario usuario = crear(CORREO, PASSWORD);
        var transaccion = new TransactionTemplate(transactionManager);
        transaccion.executeWithoutResult(estado -> {
            servicio.solicitar(CORREO);
            assertThat(archivosBuzon()).isEmpty();
        });
        esperarArchivos(1);
        String token = tokenDeBuzon();
        String tokenHash = sha256(token);
        assertThat(java.util.Base64.getUrlDecoder().decode(token)).hasSize(32);
        enTransaccion(() -> {
            var guardado = recuperaciones.findByTokenHash(tokenHash).orElseThrow();
            assertThat(guardado.getUsuario().getId()).isEqualTo(usuario.getId());
            assertThat(guardado.getTokenHash()).hasSize(64).isNotEqualTo(token);
            assertThat(recuperaciones.findByTokenHash(token)).isEmpty();
            return null;
        });
        // Fuera de la transacción de la prueba: la excepción marcaría la externa como rollback-only.
        assertThatThrownBy(() -> servicio.validar(tokenHash))
                .isInstanceOfSatisfying(pe.barberturno.common.error.NegocioException.class,
                        error -> assertThat(error.codigo()).isEqualTo(ErrorCodigo.ENLACE_NO_VALIDO));
    }

    @Test
    void confirmar_cambiaPasswordRevocaSesionesDesbloqueaYConsumeToken() throws Exception {
        Usuario usuario = crear(CORREO, PASSWORD);
        Cookie sesionAnterior = cookieSesion(login(CORREO, PASSWORD));
        for (int intento = 0; intento < 5; intento++) {
            usuario.registrarIntentoFallido(reloj.instant().plus(Duration.ofMinutes(15)), reloj.instant());
        }
        usuarios.saveAndFlush(usuario);
        int versionAnterior = usuario.getTokenVersion();

        solicitar(CORREO, null).andExpect(status().isAccepted());
        esperarArchivos(1);
        String token = tokenDeBuzon();
        validar(token).andExpect(status().isNoContent())
                .andExpect(header().string("Cache-Control", "no-store"));
        confirmar(token, "debil").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        String tokenHash = sha256(token);
        enTransaccion(() -> {
            assertThat(recuperaciones.findByTokenHash(tokenHash).orElseThrow().getUsadoEn()).isNull();
            return null;
        });

        confirmar(token, "ClaveNueva456").andExpect(status().isNoContent())
                .andExpect(header().string("Cache-Control", "no-store"));
        enTransaccion(() -> {
            Usuario actualizado = usuarios.findByCorreo(CORREO).orElseThrow();
            assertThat(actualizado.getTokenVersion()).isEqualTo(versionAnterior + 1);
            assertThat(actualizado.getIntentosFallidos()).isZero();
            assertThat(actualizado.getBloqueadoHasta()).isNull();
            assertThat(passwords.matches("ClaveNueva456", actualizado.getPasswordHash())).isTrue();
            return null;
        });
        mvc.perform(get("/api/auth/sesion").cookie(sesionAnterior)).andExpect(status().isUnauthorized());
        login(CORREO, "ClaveNueva456").andExpect(status().isOk());
        confirmar(token, "ClaveNueva456").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ENLACE_NO_VALIDO"));
    }

    @Test
    void confirmar_dosPeticionesConcurrentes_soloLaGanadoraCambiaPassword() throws Exception {
        crear(CORREO, PASSWORD);
        solicitar(CORREO, null).andExpect(status().isAccepted());
        esperarArchivos(1);
        String token = tokenDeBuzon();
        var solicitudes = java.util.List.of(
                solicitudConfirmar(token, "PrimeraClave456"),
                solicitudConfirmar(token, "SegundaClave789"));
        CountDownLatch preparadas = new CountDownLatch(2);
        CountDownLatch iniciar = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var futuros = new java.util.ArrayList<Future<ResultadoConfirmacion>>();
            for (int indice = 0; indice < solicitudes.size(); indice++) {
                final int posicion = indice;
                futuros.add(ejecutor.submit(() -> {
                    preparadas.countDown();
                    if (!iniciar.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("No se liberó la barrera de confirmación.");
                    }
                    var respuesta = mvc.perform(solicitudes.get(posicion)).andReturn().getResponse();
                    return new ResultadoConfirmacion(
                            posicion == 0 ? "PrimeraClave456" : "SegundaClave789",
                            respuesta.getStatus(), respuesta.getContentAsString());
                }));
            }
            assertThat(preparadas.await(10, TimeUnit.SECONDS)).isTrue();
            iniciar.countDown();
            var resultados = java.util.List.of(futuros.get(0).get(20, TimeUnit.SECONDS),
                    futuros.get(1).get(20, TimeUnit.SECONDS));
            assertThat(resultados).extracting(ResultadoConfirmacion::estado)
                    .containsExactlyInAnyOrder(204, 400);
            var ganador = resultados.stream().filter(r -> r.estado() == 204).findFirst().orElseThrow();
            var rechazado = resultados.stream().filter(r -> r.estado() == 400).findFirst().orElseThrow();
            assertThat(json.readTree(rechazado.cuerpo()).get("codigo").asString()).isEqualTo("ENLACE_NO_VALIDO");
            enTransaccion(() -> {
                String hashFinal = usuarios.findByCorreo(CORREO).orElseThrow().getPasswordHash();
                assertThat(passwords.matches(ganador.password(), hashFinal)).isTrue();
                assertThat(passwords.matches(
                        ganador.password().equals("PrimeraClave456") ? "SegundaClave789" : "PrimeraClave456",
                        hashFinal)).isFalse();
                return null;
            });
        }
    }

    @Test
    void solicitar_conUsuarioBloqueado_responde202RapidoYEnviaTrasLiberar() throws Exception {
        Usuario usuario = crear(CORREO, PASSWORD);
        CountDownLatch bloqueoTomado = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        BlockingQueue<Integer> pidPropietario = new ArrayBlockingQueue<>(1);
        try (var retenedor = Executors.newSingleThreadExecutor()) {
            Future<?> transaccion = retenedor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(estado -> {
                        pidPropietario.add(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        jdbc.queryForObject("select id from usuario where id = ? for update",
                                Long.class, usuario.getId());
                        bloqueoTomado.countDown();
                        esperar(liberar);
                    }));
            try {
                assertThat(bloqueoTomado.await(10, TimeUnit.SECONDS)).isTrue();
                var solicitud = conCsrf(post("/api/auth/recuperacion"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("correo", CORREO)));
                long inicio = System.nanoTime();
                mvc.perform(solicitud).andExpect(status().isAccepted())
                        .andExpect(content().string(""))
                        .andExpect(header().string("Cache-Control", "no-store"));
                assertThat(System.nanoTime() - inicio).isLessThan(Duration.ofSeconds(1).toNanos());
                comprobarEsperaPorBloqueo(pidPropietario.poll(10, TimeUnit.SECONDS));
            } finally {
                liberar.countDown();
            }
            transaccion.get(15, TimeUnit.SECONDS);
        }
        esperarArchivos(1);
        assertThat(tokenDeBuzon()).hasSize(43);
    }

    @Test
    void tokenDeUnaCuenta_noModificaOtra_yCuentaGoogleObtienePasswordLocal() throws Exception {
        Usuario propietaria = crear(CORREO, PASSWORD);
        Usuario otra = crear("google@ejemplo.test", null);
        String hashOtra = otra.getPasswordHash();
        solicitar(CORREO, null).andExpect(status().isAccepted());
        esperarArchivos(1);
        confirmar(tokenDeBuzon(), "ClaveNueva456").andExpect(status().isNoContent());
        enTransaccion(() -> {
            assertThat(passwords.matches("ClaveNueva456",
                    usuarios.findById(propietaria.getId()).orElseThrow().getPasswordHash())).isTrue();
            Usuario google = usuarios.findById(otra.getId()).orElseThrow();
            assertThat(google.getPasswordHash()).isEqualTo(hashOtra);
            assertThat(google.getPasswordHash()).isNull();
            return null;
        });

        solicitar("google@ejemplo.test", null).andExpect(status().isAccepted());
        esperarArchivos(2);
        String tokenGoogle = tokenDeBuzon();
        confirmar(tokenGoogle, "GoogleNueva123").andExpect(status().isNoContent());
        enTransaccion(() -> {
            assertThat(passwords.matches("GoogleNueva123",
                    usuarios.findById(otra.getId()).orElseThrow().getPasswordHash())).isTrue();
            return null;
        });
    }

    @Test
    void validar_rechazaVencido_reutilizadoYTokenAnteriorTrasNuevaSolicitud() throws Exception {
        crear(CORREO, PASSWORD);
        solicitar(CORREO, null).andExpect(status().isAccepted());
        esperarArchivos(1);
        String anterior = tokenDeBuzon();
        reloj.adelantar(Duration.ofMinutes(31));
        validar(anterior).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ENLACE_NO_VALIDO"))
                .andExpect(header().string("Cache-Control", "no-store"));

        solicitar(CORREO, null).andExpect(status().isAccepted());
        esperarArchivos(2);
        String nuevo = tokenDeBuzon();
        assertThat(nuevo).isNotEqualTo(anterior);
        validar(anterior).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("ENLACE_NO_VALIDO"));
        confirmar(nuevo, "ClaveNueva456").andExpect(status().isNoContent());
    }

    @Test
    void solicitar_limitaTresPorHoraYRechazaCorreoMalFormadoConNoStore() throws Exception {
        crear(CORREO, PASSWORD);
        for (int intento = 0; intento < 3; intento++) {
            solicitar(CORREO, null).andExpect(status().isAccepted());
        }
        esperarArchivos(3);
        solicitar(CORREO, null).andExpect(status().isAccepted())
                .andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        esperarEjecutorRecuperacion();
        assertThat(archivosBuzon()).hasSize(3);
        enTransaccion(() -> {
            assertThat(recuperaciones.countByUsuario_IdAndCreadoEnGreaterThanEqual(
                    usuarios.findByCorreo(CORREO).orElseThrow().getId(),
                    reloj.instant().minus(Duration.ofHours(1)))).isEqualTo(3);
            return null;
        });
        var invalido = mvc.perform(conCsrf(post("/api/auth/recuperacion"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", "no-es-correo"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();
        assertThat(invalido.getResponse().getContentAsString()).isNotBlank();
    }

    @Test
    void solicitudesYEntregas_usanColasSeparadas() {
        // Una cola llena de solicitudes no puede rechazar la entrega de un enlace ya emitido (Codex 174).
        assertThat(solicitudesExecutor).isNotSameAs(recuperacionExecutor);
        assertThat(solicitudesExecutor.getThreadNamePrefix()).isEqualTo("solicitud-recuperacion-");
        assertThat(recuperacionExecutor.getThreadNamePrefix()).isEqualTo("correo-recuperacion-");
    }

    @Test
    void postPublico_sigueExigiendoCsrf() throws Exception {
        mvc.perform(post("/api/auth/recuperacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", CORREO))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    private Usuario crear(String correo, String password) {
        var ahora = reloj.instant();
        var usuario = new Usuario("Cliente de prueba", correo, "999111222",
                password == null ? null : passwords.encode(password), Rol.CLIENTE, ahora, ahora);
        return usuarios.saveAndFlush(usuario);
    }

    private <T> T enTransaccion(Supplier<T> consulta) {
        return new TransactionTemplate(transactionManager).execute(estado -> consulta.get());
    }

    private org.springframework.test.web.servlet.ResultActions solicitar(String correo, String host)
            throws Exception {
        var solicitud = conCsrf(post("/api/auth/recuperacion"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", correo)));
        if (host != null) solicitud.header("Host", host);
        return mvc.perform(solicitud);
    }

    private org.springframework.test.web.servlet.ResultActions validar(String token) throws Exception {
        return mvc.perform(conCsrf(post("/api/auth/recuperacion/validar"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", token))));
    }

    private org.springframework.test.web.servlet.ResultActions confirmar(String token, String password)
            throws Exception {
        return mvc.perform(solicitudConfirmar(token, password));
    }

    private MockHttpServletRequestBuilder solicitudConfirmar(String token, String password) throws Exception {
        return conCsrf(post("/api/auth/recuperacion/confirmar"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ConfirmarRecuperacionDto(token, password)));
    }

    private org.springframework.test.web.servlet.ResultActions login(String correo, String password)
            throws Exception {
        return mvc.perform(conCsrf(post("/api/auth/login"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correo", correo, "password", password))));
    }

    private MockHttpServletRequestBuilder conCsrf(MockHttpServletRequestBuilder solicitud) throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/sesion")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return solicitud.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    private Cookie cookieSesion(org.springframework.test.web.servlet.ResultActions solicitud) throws Exception {
        Cookie cookie = solicitud.andReturn().getResponse().getCookie("BT_SESION");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private String tokenDeBuzon() throws Exception {
        var patron = Pattern.compile("#([A-Za-z0-9_-]{43})");
        try (var archivos = Files.list(BUZON)) {
            Path archivo = archivos.max(java.util.Comparator.comparingLong(path -> {
                try {
                    return Files.getLastModifiedTime(path).toMillis();
                } catch (java.io.IOException excepcion) {
                    throw new IllegalStateException(excepcion);
                }
            })).orElseThrow();
            return patron.matcher(Files.readString(archivo, StandardCharsets.UTF_8))
                    .results().findFirst().orElseThrow().group(1);
        }
    }

    private String contenidoBuzon() throws Exception {
        try (var archivos = Files.list(BUZON)) {
            return archivos.map(archivo -> {
                try {
                    return Files.readString(archivo, StandardCharsets.UTF_8);
                } catch (java.io.IOException excepcion) {
                    throw new IllegalStateException(excepcion);
                }
            }).reduce("", (primero, segundo) -> primero + segundo);
        }
    }

    private java.util.List<Path> archivosBuzon() {
        try (var archivos = Files.list(BUZON)) {
            return archivos.filter(archivo -> archivo.toString().endsWith(".txt")).toList();
        } catch (java.io.IOException excepcion) {
            throw new IllegalStateException(excepcion);
        }
    }

    private void esperarArchivos(int cantidad) throws Exception {
        long limite = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (archivosBuzon().size() < cantidad && System.nanoTime() < limite) {
            Thread.sleep(25);
        }
        assertThat(archivosBuzon()).hasSize(cantidad);
    }

    private void esperarEjecutorRecuperacion() throws Exception {
        long limite = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < limite) {
            if (solicitudesExecutor.getActiveCount() == 0
                    && solicitudesExecutor.getThreadPoolExecutor().getQueue().isEmpty()
                    && recuperacionExecutor.getActiveCount() == 0
                    && recuperacionExecutor.getThreadPoolExecutor().getQueue().isEmpty()) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("El ejecutor de recuperación no terminó el trabajo en segundo plano.");
    }

    private void comprobarEsperaPorBloqueo(Integer pidPropietario) throws Exception {
        assertThat(pidPropietario).isNotNull();
        long limite = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < limite) {
            Boolean bloqueada = jdbc.queryForObject("""
                    select exists (
                        select 1 from pg_stat_activity actividad
                        where ? = any(pg_blocking_pids(actividad.pid))
                    )
                    """, Boolean.class, pidPropietario);
            if (Boolean.TRUE.equals(bloqueada)) return;
            Thread.sleep(10);
        }
        throw new AssertionError("PostgreSQL no registró la espera de la solicitud en segundo plano.");
    }

    private static void esperar(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("No se liberó la transacción retenida.");
            }
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(excepcion);
        }
    }

    private void limpiarBuzon() throws Exception {
        if (!Files.exists(BUZON)) return;
        try (var archivos = Files.list(BUZON)) {
            for (Path archivo : archivos.toList()) Files.deleteIfExists(archivo);
        }
    }

    private String sha256(String texto) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(texto.getBytes(StandardCharsets.US_ASCII)));
    }

    private record ResultadoConfirmacion(String password, int estado, String cuerpo) { }
}
