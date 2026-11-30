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
 * {@code barberturno-negocio/1} (V2-DA-158, V2-DA-159, V2-DA-160).
 * Se conecta con el rol propietario ({@code BT_FLYWAY_USER}/{@code BT_FLYWAY_PASSWORD}), valida
 * el formato, el {@code slug} de confirmación, la versión actual de Flyway y la existencia de
 * todos los usuarios referenciados con el mismo identificador y correo, y reemplaza en una sola
 * transacción exclusivamente las filas del negocio objetivo sin alterar ninguna fila de otros negocios.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class RestauracionNegocioService {

    private static final Pattern IDENTIFICADOR_SQL = Pattern.compile("^[a-z0-9_]+$");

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
     * @throws IllegalArgumentException si el archivo no se puede leer, el formato es inválido o el {@code slug} no coincide
     * @throws IllegalStateException si la versión de esquema no coincide, faltan usuarios o falla la transacción SQL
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
     * versión de esquema Flyway y cuentas globales referenciadas.
     *
     * @param documento árbol JSON con formato {@code barberturno-negocio/1}
     * @param confirmarSlug {@code slug} de confirmación que debe coincidir con {@code negocio.slug}
     * @return mapa inmutable con el recuento de filas restauradas por tabla
     * @throws IllegalArgumentException si el formato, la estructura o el {@code slug} de confirmación no son válidos
     * @throws IllegalStateException si la versión de esquema difiere, falta algún usuario o falla el reemplazo SQL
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
                validarUsuariosReferenciados(con, nodoUsuarios, nodoTablas);

                ejecutarFuncionConfig(con, "app.negocio_id", Long.toString(negocioId));
                boolean existeNegocio = bloquearYValidarNegocio(con, negocioId, slugArchivo);

                List<String> tablasConNegocio = descubrirTablasConNegocioId(con);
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
                    int insertadas = insertarFilasDeNegocio(con, tabla, nodoTablas.path(tabla), negocioId);
                    recuentos.put(tabla, insertadas);
                }

                ajustarSecuenciaSiCorresponde(con, "negocio");
                for (String tabla : ordenInsercion) {
                    ajustarSecuenciaSiCorresponde(con, tabla);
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

    private void validarUsuariosReferenciados(Connection con, JsonNode nodoUsuarios, JsonNode nodoTablas)
            throws SQLException {
        List<String> faltantes = new ArrayList<>();
        Set<Long> verificados = new HashSet<>();

        try (PreparedStatement ps = con.prepareStatement("SELECT correo FROM public.usuario WHERE id = ?")) {
            for (JsonNode item : nodoUsuarios) {
                if (!item.isObject() || !item.path("id").isNumber() || !item.path("correo").isString()) {
                    throw new IllegalArgumentException("Entrada inválida en 'usuariosReferenciados'.");
                }
                long id = item.path("id").asLong();
                String correoEsperado = item.path("correo").asString();
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        faltantes.add("id=" + id + " (" + correoEsperado + ")");
                    } else {
                        String correoActual = rs.getString(1);
                        if (!correoEsperado.equals(correoActual)) {
                            faltantes.add("id=" + id + " (esperado=" + correoEsperado + ", actual=" + correoActual + ")");
                        } else {
                            verificados.add(id);
                        }
                    }
                }
            }

            Map<String, Set<String>> fkUsuarios = descubrirColumnasFkUsuario(con);
            for (Map.Entry<String, Set<String>> entrada : fkUsuarios.entrySet()) {
                JsonNode filas = nodoTablas.path(entrada.getKey());
                if (!filas.isArray()) {
                    continue;
                }
                for (JsonNode fila : filas) {
                    for (String col : entrada.getValue()) {
                        JsonNode val = fila.path(col);
                        if (val.isNumber()) {
                            long uid = val.asLong();
                            if (!verificados.contains(uid)) {
                                ps.setLong(1, uid);
                                try (ResultSet rs = ps.executeQuery()) {
                                    if (!rs.next()) {
                                        faltantes.add("id=" + uid + " (en " + entrada.getKey() + "." + col + ")");
                                    } else {
                                        verificados.add(uid);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!faltantes.isEmpty()) {
            throw new IllegalStateException(
                    "Faltan usuarios referenciados en la base de datos: " + String.join(", ", faltantes));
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
        if (filasNode == null || filasNode.isMissingNode() || filasNode.isNull()) {
            return 0;
        }
        if (!filasNode.isArray()) {
            throw new IllegalArgumentException("El contenido de la tabla '" + tabla + "' debe ser un arreglo JSON.");
        }
        if (filasNode.isEmpty()) {
            return 0;
        }

        List<ColumnaMeta> columnas = columnasDe(con, tabla);
        String sql = construirSqlInsert(tabla, columnas);
        int total = 0;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (JsonNode fila : filasNode) {
                if (!fila.isObject()) {
                    throw new IllegalArgumentException("Cada fila de '" + tabla + "' debe ser un objeto JSON.");
                }
                JsonNode negNode = fila.path("negocio_id");
                if (!negNode.isNumber() || negNode.asLong() != negocioId) {
                    throw new IllegalArgumentException("La tabla '" + tabla
                            + "' contiene una fila cuyo negocio_id no coincide con el negocio restaurado.");
                }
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

    private void ajustarSecuenciaSiCorresponde(Connection con, String tabla) throws SQLException {
        validarIdentificador(tabla);
        boolean tieneId = false;
        for (ColumnaMeta col : columnasDe(con, tabla)) {
            if ("id".equals(col.nombre())) {
                tieneId = true;
                break;
            }
        }
        if (!tieneId) {
            return;
        }
        String seqCompleta;
        try (PreparedStatement ps = con.prepareStatement("SELECT pg_get_serial_sequence(?, 'id')")) {
            ps.setString(1, "public.\"" + tabla + "\"");
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return;
                }
                seqCompleta = rs.getString(1);
            }
        }
        if (seqCompleta == null || seqCompleta.isBlank()) {
            return;
        }
        Long maxId;
        try (PreparedStatement ps = con.prepareStatement("SELECT max(id) FROM public.\"" + tabla + "\"");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            long valor = rs.getLong(1);
            maxId = rs.wasNull() ? null : valor;
        }
        if (maxId == null) {
            return;
        }
        String nombreSeq = seqCompleta.contains(".")
                ? seqCompleta.substring(seqCompleta.lastIndexOf('.') + 1).replace("\"", "")
                : seqCompleta.replace("\"", "");
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT setval(?,
                    greatest(
                        ?,
                        coalesce((SELECT last_value FROM pg_sequences WHERE schemaname = 'public' AND sequencename = ?), ?),
                        coalesce((SELECT start_value FROM pg_sequences WHERE schemaname = 'public' AND sequencename = ?), ?)
                    ),
                    true)
                """)) {
            ps.setString(1, seqCompleta);
            ps.setLong(2, maxId);
            ps.setString(3, nombreSeq);
            ps.setLong(4, maxId);
            ps.setString(5, nombreSeq);
            ps.setLong(6, maxId);
            ps.executeQuery();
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
