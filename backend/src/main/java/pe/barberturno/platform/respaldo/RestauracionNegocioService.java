package pe.barberturno.platform.respaldo;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.postgresql.util.PGobject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Restauración lógica transaccional de un único negocio a partir de un archivo de exportación
 * {@code barberturno-negocio/1} (V2-DA-158, V2-DA-159, V2-DA-160, V2-DA-161, V2-DA-162).
 * <p>
 * Se conecta con el rol propietario ({@code BT_FLYWAY_USER}/{@code BT_FLYWAY_PASSWORD}) y, antes
 * de realizar ningún cambio en la base de datos, valida:
 * <ul>
 *   <li>El formato {@code barberturno-negocio/1}, el {@code slug} de confirmación y la coincidencia
 *       exacta de {@code versionEsquema} con la última versión aplicada de Flyway.</li>
 *   <li>Que el objeto {@code tablas} contenga exactamente las tablas con {@code negocio_id} del
 *       esquema menos las tablas transitorias excluidas ({@code operacion_pendiente},
 *       {@code evento_whatsapp_entrante}, {@code turno_ia} y {@code llamada_ia}, V2-DA-161 y
 *       V2-DA-162), cada una como arreglo JSON cuyas filas pertenecen al negocio restaurado.</li>
 *   <li>Que todos los identificadores de usuario referenciados en las filas del archivo (columnas
 *       con clave foránea a {@code usuario} descubiertas en {@code pg_constraint}) figuren en
 *       {@code usuariosReferenciados} con su correo y coincidan con {@code public.usuario}.</li>
 *   <li>Que para toda tabla con columna de identidad o secuencia ({@code negocio} y las tablas
 *       exportables), el identificador máximo presente en el archivo no supere el {@code last_value}
 *       actual de su secuencia en {@code pg_sequences}, sin invocar nunca {@code setval} (V2-DA-160).</li>
 * </ul>
 * En una sola transacción borra las filas actuales del negocio (incluidas las de las cuatro tablas
 * transitorias excluidas, que no se reinsertan) y restaura sus datos persistentes —incluyendo el
 * historial en {@code conversacion} y {@code mensaje_whatsapp}— sin alterar ninguna fila de otros negocios.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class RestauracionNegocioService {

    private static final Pattern IDENTIFICADOR_SQL = Pattern.compile("^[a-z0-9_]+$");

    private static final Set<String> TABLAS_TRANSITORIAS_EXCLUIDAS = Set.of(
            "evento_whatsapp_entrante",
            "llamada_ia",
            "operacion_pendiente",
            "turno_ia");

    private final JsonMapper mapper;
    private final String url;
    private final String usuarioPropietario;
    private final String passwordPropietario;

    /**
     * Construye el servicio de restauración con el serializador JSON y las credenciales del rol propietario.
     *
     * @param mapper lector y escritor JSON Jackson 3
     * @param url dirección JDBC de la base de datos configurada en la aplicación
     * @param usuarioPropietario rol propietario del esquema ({@code spring.flyway.user})
     * @param passwordPropietario credencial del rol propietario ({@code spring.flyway.password})
     */
    public RestauracionNegocioService(JsonMapper mapper,
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.flyway.user:${BT_FLYWAY_USER:barberturno_v2}}") String usuarioPropietario,
            @Value("${spring.flyway.password:${BT_FLYWAY_PASSWORD:}}") String passwordPropietario) {
        this.mapper = mapper;
        this.url = url;
        this.usuarioPropietario = usuarioPropietario;
        this.passwordPropietario = passwordPropietario;
    }

    /**
     * Lee el archivo JSON de exportación en UTF-8 y restaura el negocio si el {@code slug} de confirmación
     * coincide, dentro de una única transacción con el rol propietario.
     *
     * @param archivo ruta del archivo JSON {@code barberturno-negocio/1}
     * @param confirmarSlug {@code slug} explícito que debe coincidir con el del negocio exportado
     * @return mapa inmutable con el recuento de filas restauradas por tabla
     * @throws IllegalArgumentException si el archivo no se puede leer, el formato o las tablas son inválidos
     *         o el {@code slug} no coincide
     * @throws IllegalStateException si la versión de esquema difiere, faltan usuarios, algún id supera
     *         la secuencia actual o falla la transacción SQL
     */
    public Map<String, Integer> restaurar(Path archivo, String confirmarSlug) {
        if (archivo == null || !Files.isRegularFile(archivo)) {
            throw new IllegalArgumentException("El archivo de restauración no existe: " + archivo);
        }
        final String contenido;
        try {
            contenido = Files.readString(archivo, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer el archivo de restauración.", e);
        }
        return restaurar(mapper.readTree(contenido), confirmarSlug);
    }

    /**
     * Restaura el negocio representado en el árbol JSON tras validar formato, {@code slug} de confirmación,
     * versión de esquema Flyway, conjunto exacto de tablas exportables, cuentas globales referenciadas
     * y límites de secuencias de la base de datos.
     *
     * @param documento árbol JSON con formato {@code barberturno-negocio/1}
     * @param confirmarSlug {@code slug} de confirmación que debe coincidir con {@code negocio.slug}
     * @return mapa inmutable con el recuento de filas restauradas por tabla
     * @throws IllegalArgumentException si el formato, las tablas o el {@code slug} de confirmación no son válidos
     * @throws IllegalStateException si la versión de esquema difiere, falta algún usuario en
     *         {@code usuariosReferenciados} o en la base, algún id supera su secuencia o falla el reemplazo SQL
     */
    public Map<String, Integer> restaurar(JsonNode documento, String confirmarSlug) {
        if (confirmarSlug == null || confirmarSlug.isBlank()) {
            throw new IllegalArgumentException("Se requiere el slug de confirmación para restaurar un negocio.");
        }
        if (documento == null || !documento.isObject()) {
            throw new IllegalArgumentException("El documento de exportación debe ser un objeto JSON.");
        }
        String formato = textoObligatorio(documento, "formato");
        if (!ExportacionNegocioService.FORMATO.equals(formato)) {
            throw new IllegalArgumentException("Formato de exportación no válido: " + formato);
        }
        String versionArchivo = textoObligatorio(documento, "versionEsquema");
        JsonNode nodoNegocio = documento.path("negocio");
        if (!nodoNegocio.isObject()) {
            throw new IllegalArgumentException("El documento de exportación no contiene el objeto 'negocio'.");
        }
        JsonNode idNode = nodoNegocio.path("id");
        if (!idNode.isNumber() || idNode.asLong() <= 0) {
            throw new IllegalArgumentException("El identificador del negocio exportado no es válido.");
        }
        long negocioId = idNode.asLong();
        String slugArchivo = textoObligatorio(nodoNegocio, "slug");
        if (!slugArchivo.equals(confirmarSlug.trim())) {
            throw new IllegalArgumentException("El slug de confirmación '" + confirmarSlug.trim()
                    + "' no coincide con el slug del archivo '" + slugArchivo + "'.");
        }
        JsonNode nodoTablas = documento.path("tablas");
        if (!nodoTablas.isObject()) {
            throw new IllegalArgumentException("El documento de exportación no contiene el objeto 'tablas'.");
        }
        JsonNode nodoUsuarios = documento.path("usuariosReferenciados");
        if (!nodoUsuarios.isArray()) {
            throw new IllegalArgumentException("El documento de exportación no contiene 'usuariosReferenciados'.");
        }

        try (Connection con = DriverManager.getConnection(url, usuarioPropietario, passwordPropietario)) {
            con.setAutoCommit(false);
            try {
                ejecutarFuncionConfig(con, "search_path", "pg_catalog, public");
                ejecutarFuncionConfig(con, "lock_timeout", "10s");

                validarVersionEsquema(con, versionArchivo);

                List<String> tablasConNegocio = descubrirTablasConNegocioId(con);
                List<String> tablasExportables = tablasConNegocio.stream()
                        .filter(t -> !TABLAS_TRANSITORIAS_EXCLUIDAS.contains(t))
                        .toList();

                validarTablasCompletas(nodoTablas, tablasExportables, negocioId);
                validarUsuariosReferenciados(con, nodoUsuarios, nodoTablas, tablasExportables);
                validarSecuencias(con, nodoNegocio, nodoTablas, tablasExportables);

                ejecutarFuncionConfig(con, "app.negocio_id", Long.toString(negocioId));
                boolean existeNegocio = bloquearYValidarNegocio(con, negocioId, slugArchivo);

                List<String> ordenBorrado = calcularOrdenBorrado(con, tablasConNegocio);
                List<String> ordenInsercion = new ArrayList<>(ordenBorrado);
                Collections.reverse(ordenInsercion);

                prepararPoliticasRestrictivasRls(con, negocioId);
                for (String tabla : ordenBorrado) {
                    borrarFilasDeNegocio(con, tabla, negocioId);
                }

                Map<String, Integer> recuentos = new LinkedHashMap<>();
                restaurarFilaNegocio(con, nodoNegocio, negocioId, existeNegocio);
                recuentos.put("negocio", 1);

                for (String tabla : ordenInsercion) {
                    if (TABLAS_TRANSITORIAS_EXCLUIDAS.contains(tabla)) {
                        continue;
                    }
                    int insertadas = insertarFilasDeNegocio(con, tabla, nodoTablas.path(tabla), negocioId);
                    recuentos.put(tabla, insertadas);
                }

                ejecutarFuncionConfig(con, "app.negocio_id", "");
                con.commit();
                return Collections.unmodifiableMap(recuentos);
            } catch (Exception e) {
                try {
                    con.rollback();
                } catch (SQLException ignored) {
                }
                if (e instanceof IllegalArgumentException iae) {
                    throw iae;
                }
                if (e instanceof IllegalStateException ise) {
                    throw ise;
                }
                throw new IllegalStateException("Fallo al restaurar el negocio '" + slugArchivo + "'.", e);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo abrir la conexión de propietario para la restauración.", e);
        }
    }

    private void validarVersionEsquema(Connection con, String versionArchivo) throws SQLException {
        String versionActual = null;
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT version FROM public.flyway_schema_history
                WHERE success = true AND version IS NOT NULL
                ORDER BY installed_rank DESC LIMIT 1
                """);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                versionActual = rs.getString(1);
            }
        }
        if (!versionArchivo.equals(versionActual)) {
            throw new IllegalStateException("La versión de esquema del archivo (" + versionArchivo
                    + ") no coincide con la versión actual de Flyway (" + versionActual + ").");
        }
    }

    private void validarTablasCompletas(JsonNode nodoTablas, List<String> tablasExportables, long negocioId) {
        Set<String> esperadas = new TreeSet<>(tablasExportables);
        Set<String> presentes = new TreeSet<>();
        nodoTablas.properties().forEach(e -> presentes.add(e.getKey()));

        Set<String> faltantes = new TreeSet<>(esperadas);
        faltantes.removeAll(presentes);
        if (!faltantes.isEmpty()) {
            throw new IllegalArgumentException(
                    "El archivo de exportación está incompleto; faltan las tablas: " + String.join(", ", faltantes));
        }

        Set<String> sobrantes = new TreeSet<>(presentes);
        sobrantes.removeAll(esperadas);
        if (!sobrantes.isEmpty()) {
            throw new IllegalArgumentException(
                    "El archivo de exportación contiene tablas no permitidas o desconocidas: "
                            + String.join(", ", sobrantes));
        }

        for (String tabla : esperadas) {
            JsonNode arreglo = nodoTablas.get(tabla);
            if (arreglo == null || !arreglo.isArray()) {
                throw new IllegalArgumentException(
                        "El contenido de la tabla '" + tabla + "' en 'tablas' debe ser un arreglo JSON.");
            }
            for (JsonNode fila : arreglo) {
                if (!fila.isObject()) {
                    throw new IllegalArgumentException("Cada fila de '" + tabla + "' debe ser un objeto JSON.");
                }
                JsonNode negNode = fila.path("negocio_id");
                if (!negNode.isNumber() || negNode.asLong() != negocioId) {
                    throw new IllegalArgumentException("La tabla '" + tabla
                            + "' contiene una fila cuyo negocio_id no coincide con el negocio restaurado.");
                }
            }
        }
    }

    private void validarUsuariosReferenciados(Connection con, JsonNode nodoUsuarios, JsonNode nodoTablas,
            List<String> tablasExportables) throws SQLException {
        Map<Long, String> declaradosEnArchivo = new LinkedHashMap<>();
        for (JsonNode item : nodoUsuarios) {
            if (!item.isObject() || !item.path("id").isNumber() || !item.path("correo").isString()) {
                throw new IllegalArgumentException("Entrada inválida en 'usuariosReferenciados'.");
            }
            long id = item.path("id").asLong();
            String correoEsperado = item.path("correo").asString();
            if (id <= 0 || correoEsperado.isBlank()) {
                throw new IllegalArgumentException("Entrada inválida en 'usuariosReferenciados'.");
            }
            String previo = declaradosEnArchivo.put(id, correoEsperado);
            if (previo != null && !previo.equals(correoEsperado)) {
                throw new IllegalArgumentException(
                        "Usuario duplicado con correos distintos en 'usuariosReferenciados': id=" + id);
            }
        }

        Map<String, Set<String>> fkUsuarios = descubrirColumnasFkUsuario(con);
        Set<Long> referenciadosEnFilas = new TreeSet<>();
        for (String tabla : tablasExportables) {
            Set<String> columnasFk = fkUsuarios.get(tabla);
            if (columnasFk == null || columnasFk.isEmpty()) {
                continue;
            }
            for (JsonNode fila : nodoTablas.path(tabla)) {
                for (String col : columnasFk) {
                    JsonNode val = fila.path(col);
                    if (val != null && !val.isNull() && !val.isMissingNode()) {
                        if (!val.isNumber() || val.asLong() <= 0) {
                            throw new IllegalArgumentException(
                                    "Identificador de usuario inválido en '" + tabla + "." + col + "'.");
                        }
                        referenciadosEnFilas.add(val.asLong());
                    }
                }
            }
        }

        List<String> faltantes = new ArrayList<>();
        if (declaradosEnArchivo.isEmpty()) {
            faltantes.add("usuariosReferenciados está vacío");
        }
        for (Long uid : referenciadosEnFilas) {
            if (!declaradosEnArchivo.containsKey(uid)) {
                faltantes.add("id=" + uid + " (referenciado en tablas pero ausente en usuariosReferenciados)");
            }
        }

        try (PreparedStatement ps = con.prepareStatement("SELECT correo FROM public.usuario WHERE id = ?")) {
            for (Map.Entry<Long, String> entrada : declaradosEnArchivo.entrySet()) {
                long id = entrada.getKey();
                String correoEsperado = entrada.getValue();
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        faltantes.add("id=" + id + " (" + correoEsperado + ")");
                    } else {
                        String correoActual = rs.getString(1);
                        if (!correoEsperado.equals(correoActual)) {
                            faltantes.add("id=" + id + " (esperado=" + correoEsperado + ", actual=" + correoActual + ")");
                        }
                    }
                }
            }
        }

        if (!faltantes.isEmpty()) {
            throw new IllegalStateException(
                    "Faltan usuarios referenciados en la base de datos o en 'usuariosReferenciados': "
                            + String.join(", ", faltantes));
        }
    }

    private void validarSecuencias(Connection con, JsonNode nodoNegocio, JsonNode nodoTablas,
            List<String> tablasExportables) throws SQLException {
        validarSecuenciaDeTabla(con, "negocio", List.of(nodoNegocio));
        for (String tabla : tablasExportables) {
            validarSecuenciaDeTabla(con, tabla, nodoTablas.path(tabla));
        }
    }

    private void validarSecuenciaDeTabla(Connection con, String tabla, Iterable<JsonNode> filas) throws SQLException {
        validarIdentificador(tabla);
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT a.attname AS columna,
                       s.last_value AS ultimo_valor
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
                JOIN pg_class cs ON cs.oid = pg_get_serial_sequence(format('public.%I', c.relname), a.attname)::regclass
                JOIN pg_namespace ns ON ns.oid = cs.relnamespace
                JOIN pg_sequences s ON s.schemaname = ns.nspname AND s.sequencename = cs.relname
                WHERE n.nspname = 'public'
                  AND c.relname = ?
                """)) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String columna = rs.getString("columna");
                    long ultimoValor = rs.getLong("ultimo_valor");
                    boolean secuenciaSinUsar = rs.wasNull();

                    Long maxIdArchivo = null;
                    for (JsonNode fila : filas) {
                        JsonNode valNode = fila.path(columna);
                        if (valNode == null || valNode.isNull() || valNode.isMissingNode() || !valNode.isNumber()) {
                            throw new IllegalArgumentException(
                                    "Falta el identificador numérico '" + columna + "' en una fila de '" + tabla + "'.");
                        }
                        long idFila = valNode.asLong();
                        if (idFila <= 0) {
                            throw new IllegalArgumentException(
                                    "Identificador no positivo (" + idFila + ") en '" + tabla + "." + columna + "'.");
                        }
                        maxIdArchivo = (maxIdArchivo == null) ? idFila : Math.max(maxIdArchivo, idFila);
                    }

                    if (maxIdArchivo != null && (secuenciaSinUsar || maxIdArchivo > ultimoValor)) {
                        throw new IllegalStateException("La tabla '" + tabla + "' contiene un id ("
                                + maxIdArchivo + ") mayor que la secuencia actual ("
                                + (secuenciaSinUsar ? "sin usar" : ultimoValor)
                                + "): el archivo no procede de esta base.");
                    }
                }
            }
        }
    }

    private boolean bloquearYValidarNegocio(Connection con, long negocioId, String slugArchivo) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT id FROM public.negocio WHERE slug = ? AND id <> ? FOR UPDATE")) {
            ps.setString(1, slugArchivo);
            ps.setLong(2, negocioId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalStateException(
                            "El slug '" + slugArchivo + "' está ocupado por otro negocio (id=" + rs.getLong(1) + ").");
                }
            }
        }
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT id FROM public.negocio WHERE id = ? FOR UPDATE")) {
            ps.setLong(1, negocioId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void prepararPoliticasRestrictivasRls(Connection con, long negocioId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE public.cliente SET anonimizada_en = CURRENT_TIMESTAMP WHERE negocio_id = ?")) {
            ps.setLong(1, negocioId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = con.prepareStatement("""
                UPDATE public.mensaje_whatsapp
                SET estado = 'FALLIDO', error_codigo = 'MENSAJE_CADUCADO', actualizado_en = CURRENT_TIMESTAMP
                WHERE negocio_id = ? AND estado = 'PENDIENTE'
                """)) {
            ps.setLong(1, negocioId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = con.prepareStatement("""
                UPDATE public.turno_ia
                SET estado = 'DESCARTADO', texto = NULL, reclamado_hasta = NULL, actualizado_en = CURRENT_TIMESTAMP
                WHERE negocio_id = ? AND estado = 'PENDIENTE'
                """)) {
            ps.setLong(1, negocioId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = con.prepareStatement("""
                UPDATE public.operacion_pendiente
                SET estado = 'ANULADA', actualizado_en = CURRENT_TIMESTAMP
                WHERE negocio_id = ? AND estado = 'VIGENTE'
                """)) {
            ps.setLong(1, negocioId);
            ps.executeUpdate();
        }
    }

    private void borrarFilasDeNegocio(Connection con, String tabla, long negocioId) throws SQLException {
        validarIdentificador(tabla);
        try (PreparedStatement ps = con.prepareStatement(
                "DELETE FROM public.\"" + tabla + "\" WHERE negocio_id = ?")) {
            ps.setLong(1, negocioId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT count(*) FROM public.\"" + tabla + "\" WHERE negocio_id = ?")) {
            ps.setLong(1, negocioId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                long restantes = rs.getLong(1);
                if (restantes != 0L) {
                    throw new IllegalStateException(
                            "RLS impide completar el borrado en la tabla " + tabla + " (restantes=" + restantes + ").");
                }
            }
        }
    }

    private void restaurarFilaNegocio(Connection con, JsonNode nodoNegocio, long negocioId, boolean existeNegocio)
            throws SQLException {
        List<ColumnaMeta> columnas = columnasDe(con, "negocio");
        if (existeNegocio) {
            List<ColumnaMeta> actualizables = columnas.stream()
                    .filter(c -> !"id".equals(c.nombre()))
                    .toList();
            List<String> asignaciones = new ArrayList<>(actualizables.size());
            for (ColumnaMeta col : actualizables) {
                validarIdentificador(col.nombre());
                asignaciones.add("\"" + col.nombre() + "\" = ?");
            }
            String sql = "UPDATE public.negocio SET " + String.join(", ", asignaciones) + " WHERE id = ?";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int idx = 1;
                for (ColumnaMeta col : actualizables) {
                    asignarParametro(ps, idx++, "negocio", col, nodoNegocio.path(col.nombre()));
                }
                ps.setLong(idx, negocioId);
                int filas = ps.executeUpdate();
                if (filas != 1) {
                    throw new IllegalStateException("No se pudo actualizar la fila del negocio " + negocioId);
                }
            }
        } else {
            String sql = construirSqlInsert("negocio", columnas);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int idx = 1;
                for (ColumnaMeta col : columnas) {
                    asignarParametro(ps, idx++, "negocio", col, nodoNegocio.path(col.nombre()));
                }
                ps.executeUpdate();
            }
            // Sustituye la fila piloto creada por el disparador negocio_suscripcion_inicial (§2.4 punto 4).
            try (PreparedStatement ps = con.prepareStatement(
                    "DELETE FROM public.suscripcion WHERE negocio_id = ?")) {
                ps.setLong(1, negocioId);
                ps.executeUpdate();
            }
        }
    }

    private int insertarFilasDeNegocio(Connection con, String tabla, JsonNode filasNode, long negocioId)
            throws SQLException {
        validarIdentificador(tabla);
        if ("suscripcion".equals(tabla) || "vinculo_cliente".equals(tabla)) {
            // Limpia filas creadas automáticamente por disparadores (negocio_suscripcion_inicial / cliente_vinculo_trg).
            try (PreparedStatement ps = con.prepareStatement(
                    "DELETE FROM public.\"" + tabla + "\" WHERE negocio_id = ?")) {
                ps.setLong(1, negocioId);
                ps.executeUpdate();
            }
        }
        if (filasNode == null || filasNode.isMissingNode() || filasNode.isNull() || filasNode.isEmpty()) {
            return 0;
        }

        List<ColumnaMeta> columnas = columnasDe(con, tabla);
        String sql = construirSqlInsert(tabla, columnas);
        int total = 0;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (JsonNode fila : filasNode) {
                int idx = 1;
                for (ColumnaMeta col : columnas) {
                    asignarParametro(ps, idx++, tabla, col, fila.path(col.nombre()));
                }
                ps.executeUpdate();
                total++;
            }
        }
        return total;
    }

    private String construirSqlInsert(String tabla, List<ColumnaMeta> columnas) {
        validarIdentificador(tabla);
        List<String> nombres = new ArrayList<>(columnas.size());
        List<String> marcadores = new ArrayList<>(columnas.size());
        boolean tieneIdentity = false;
        for (ColumnaMeta col : columnas) {
            validarIdentificador(col.nombre());
            nombres.add("\"" + col.nombre() + "\"");
            marcadores.add("?");
            if (col.esIdentity()) {
                tieneIdentity = true;
            }
        }
        String clausulaOverriding = tieneIdentity ? " OVERRIDING SYSTEM VALUE" : "";
        return "INSERT INTO public.\"" + tabla + "\" (" + String.join(", ", nombres) + ")"
                + clausulaOverriding + " VALUES (" + String.join(", ", marcadores) + ")";
    }

    private void asignarParametro(PreparedStatement ps, int idx, String tabla, ColumnaMeta col, JsonNode valorNode)
            throws SQLException {
        if ("canal_whatsapp".equals(tabla)) {
            if ("token_cifrado".equals(col.nombre())) {
                ps.setObject(idx, null);
                return;
            }
            if ("estado".equals(col.nombre())) {
                ps.setString(idx, "DESCONECTADO");
                return;
            }
        }
        if (valorNode == null || valorNode.isNull() || valorNode.isMissingNode()) {
            ps.setObject(idx, null);
            return;
        }
        switch (col.udtName()) {
            case "int8" -> ps.setLong(idx, valorNode.asLong());
            case "int4" -> ps.setInt(idx, valorNode.asInt());
            case "int2" -> ps.setShort(idx, (short) valorNode.asInt());
            case "numeric" -> ps.setBigDecimal(idx, valorNode.isNumber()
                    ? valorNode.decimalValue()
                    : new BigDecimal(valorNode.asString()));
            case "bool" -> ps.setBoolean(idx, valorNode.asBoolean());
            case "timestamptz" -> ps.setTimestamp(idx, Timestamp.from(parsearInstante(valorNode.asString())));
            case "date" -> ps.setDate(idx, Date.valueOf(LocalDate.parse(valorNode.asString())));
            case "time" -> ps.setTime(idx, Time.valueOf(LocalTime.parse(valorNode.asString())));
            case "bytea" -> ps.setBytes(idx, Base64.getDecoder().decode(valorNode.asString()));
            case "jsonb", "json" -> {
                PGobject jsonObj = new PGobject();
                jsonObj.setType(col.udtName());
                jsonObj.setValue(valorNode.isString()
                        ? valorNode.asString()
                        : mapper.writeValueAsString(valorNode));
                ps.setObject(idx, jsonObj);
            }
            default -> ps.setString(idx, valorNode.asString());
        }
    }

    private static Instant parsearInstante(String texto) {
        try {
            return Instant.parse(texto);
        } catch (Exception ignored) {
            return OffsetDateTime.parse(texto).toInstant();
        }
    }

    private List<String> descubrirTablasConNegocioId(Connection con) throws SQLException {
        List<String> tablas = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT c.relname
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attname = 'negocio_id' AND NOT a.attisdropped
                WHERE n.nspname = 'public' AND c.relkind = 'r'
                ORDER BY c.relname
                """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tablas.add(rs.getString(1));
            }
        }
        return tablas;
    }

    private List<String> calcularOrdenBorrado(Connection con, List<String> tablasConNegocio) throws SQLException {
        Set<String> conjunto = new HashSet<>(tablasConNegocio);
        Map<String, Set<String>> hijosDePadre = new HashMap<>();
        for (String t : tablasConNegocio) {
            hijosDePadre.put(t, new HashSet<>());
        }
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT c_hijo.relname AS hijo, c_padre.relname AS padre
                FROM pg_constraint f
                JOIN pg_class c_hijo ON c_hijo.oid = f.conrelid
                JOIN pg_class c_padre ON c_padre.oid = f.confrelid
                JOIN pg_namespace n ON n.oid = c_hijo.relnamespace
                WHERE f.contype = 'f'
                  AND n.nspname = 'public'
                  AND c_hijo.oid <> c_padre.oid
                """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String hijo = rs.getString("hijo");
                String padre = rs.getString("padre");
                if (conjunto.contains(hijo) && conjunto.contains(padre)) {
                    hijosDePadre.get(padre).add(hijo);
                }
            }
        }
        // Dependencia por disparador cliente_vinculo_trg: cliente inserta en vinculo_cliente.
        if (conjunto.contains("cliente") && conjunto.contains("vinculo_cliente")) {
            hijosDePadre.get("cliente").add("vinculo_cliente");
        }

        List<String> pendientes = new ArrayList<>(tablasConNegocio);
        Collections.sort(pendientes);
        List<String> ordenBorrado = new ArrayList<>(pendientes.size());

        while (!pendientes.isEmpty()) {
            String elegida = null;
            for (String candidata : pendientes) {
                Set<String> hijos = hijosDePadre.getOrDefault(candidata, Set.of());
                boolean tieneHijoPendiente = false;
                for (String h : hijos) {
                    if (pendientes.contains(h)) {
                        tieneHijoPendiente = true;
                        break;
                    }
                }
                if (!tieneHijoPendiente) {
                    elegida = candidata;
                    break;
                }
            }
            if (elegida == null) {
                throw new IllegalStateException("Dependencias cíclicas no soportadas entre tablas con negocio_id.");
            }
            ordenBorrado.add(elegida);
            pendientes.remove(elegida);
        }
        return ordenBorrado;
    }

    private Map<String, Set<String>> descubrirColumnasFkUsuario(Connection con) throws SQLException {
        Map<String, Set<String>> resultado = new HashMap<>();
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT c.relname AS tabla, a.attname AS columna
                FROM pg_constraint f
                JOIN pg_class c ON c.oid = f.conrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = f.conkey[1]
                WHERE f.contype = 'f'
                  AND f.confrelid = 'public.usuario'::regclass
                  AND n.nspname = 'public'
                  AND cardinality(f.conkey) = 1
                  AND EXISTS (
                      SELECT 1 FROM pg_attribute b
                      WHERE b.attrelid = c.oid AND b.attname = 'negocio_id' AND NOT b.attisdropped
                  )
                """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                resultado.computeIfAbsent(rs.getString("tabla"), k -> new TreeSet<>())
                        .add(rs.getString("columna"));
            }
        }
        return resultado;
    }

    private List<ColumnaMeta> columnasDe(Connection con, String tabla) throws SQLException {
        validarIdentificador(tabla);
        List<ColumnaMeta> columnas = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT column_name, data_type, udt_name, is_identity
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ?
                ORDER BY ordinal_position
                """)) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    columnas.add(new ColumnaMeta(
                            rs.getString("column_name"),
                            rs.getString("data_type"),
                            rs.getString("udt_name"),
                            "YES".equalsIgnoreCase(rs.getString("is_identity"))));
                }
            }
        }
        return columnas;
    }

    private static void ejecutarFuncionConfig(Connection con, String parametro, String valor) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT set_config(?, ?, true)")) {
            ps.setString(1, parametro);
            ps.setString(2, valor);
            ps.execute();
        }
    }

    private static String textoObligatorio(JsonNode padre, String campo) {
        JsonNode nodo = padre.path(campo);
        if (!nodo.isString() || nodo.asString().isBlank()) {
            throw new IllegalArgumentException("El campo '" + campo + "' es obligatorio y debe ser texto.");
        }
        return nodo.asString();
    }

    private static void validarIdentificador(String identificador) {
        if (identificador == null || !IDENTIFICADOR_SQL.matcher(identificador).matches()) {
            throw new IllegalStateException("Identificador SQL no válido: " + identificador);
        }
    }

    private record ColumnaMeta(String nombre, String dataType, String udtName, boolean esIdentity) {
    }
}
