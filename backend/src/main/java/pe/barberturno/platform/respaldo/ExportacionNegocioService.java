package pe.barberturno.platform.respaldo;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.platform.RolPlataforma;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Exportación lógica completa de un negocio en formato JSON {@code barberturno-negocio/1}
 * (V2-DA-157, V2-DA-161).
 * Audita la operación en {@code auditoria_plataforma} con la acción {@code EXPORTAR_NEGOCIO} y lee
 * las tablas con columna {@code negocio_id} dentro del contexto RLS del negocio en una única
 * transacción de solo lectura con aislamiento {@code REPEATABLE READ}, excluyendo la tabla global
 * {@code usuario}, los secretos cifrados de {@code canal_whatsapp} y las tablas transitorias o de
 * capacidades {@code operacion_pendiente}, {@code evento_whatsapp_entrante}, {@code turno_ia} y
 * {@code llamada_ia} (colas y operaciones efímeras con nonces, cargas crudas del webhook y trabajo
 * de IA en curso), mientras conserva {@code conversacion} y {@code mensaje_whatsapp} como historial.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class ExportacionNegocioService {

    /** Identificador de formato exigido por la especificación V2-DA-157. */
    public static final String FORMATO = "barberturno-negocio/1";

    private static final Pattern IDENTIFICADOR_SQL = Pattern.compile("^[a-z0-9_]+$");

    private static final Set<String> TABLAS_TRANSITORIAS_EXCLUIDAS = Set.of(
            "evento_whatsapp_entrante",
            "llamada_ia",
            "operacion_pendiente",
            "turno_ia");

    private final JdbcTemplate jdbc;
    private final EjecutorEnNegocio ejecutor;
    private final Clock clock;
    private final JsonMapper mapper;
    private final TransactionTemplate transaccionEscritura;
    private final TransactionTemplate transaccionLecturaRepetible;

    /**
     * Resultado inmutable de la exportación lógica de un negocio listo para su descarga o restauración.
     *
     * @param nombreArchivo nombre sugerido {@code negocio-{slug}-{fecha}.json} en zona de Lima
     * @param slug identificador corto del negocio exportado
     * @param contenido representación JSON codificada en UTF-8
     * @param documento árbol JSON estructurado de la exportación
     * @author Sohnny Walter Lima Infanzón
     * @version 2.0
     */
    public record ArchivoExportacion(
            String nombreArchivo,
            String slug,
            byte[] contenido,
            ObjectNode documento) {
    }

    /**
     * Construye el servicio de exportación con acceso JDBC, delimitador de ámbito RLS y reloj del servidor.
     *
     * @param jdbc plantilla JDBC conectada con el rol operativo de la aplicación
     * @param gestor administrador de transacciones JPA/JDBC que instala el contexto RLS
     * @param ejecutor delimitador de ámbito por negocio para operaciones fuera de rutas locales
     * @param clock fuente única de tiempo del servidor
     * @param mapper serializador Jackson 3 del proyecto
     */
    public ExportacionNegocioService(JdbcTemplate jdbc, PlatformTransactionManager gestor,
            EjecutorEnNegocio ejecutor, Clock clock, JsonMapper mapper) {
        this.jdbc = jdbc;
        this.ejecutor = ejecutor;
        this.clock = clock;
        this.mapper = mapper;
        this.transaccionEscritura = new TransactionTemplate(gestor);
        this.transaccionEscritura.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transaccionLecturaRepetible = new TransactionTemplate(gestor);
        this.transaccionLecturaRepetible.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transaccionLecturaRepetible.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.transaccionLecturaRepetible.setReadOnly(true);
    }

    /**
     * Valida el rol {@code ADMIN_PLATAFORMA}, audita {@code EXPORTAR_NEGOCIO} y construye una instantánea
     * coherente {@code REPEATABLE READ} de solo lectura bajo el contexto RLS del negocio solicitado.
     *
     * @param negocioId identificador primario del negocio a exportar
     * @param actor identidad autenticada con rol global de plataforma
     * @return archivo JSON UTF-8 con metadatos y árbol de la exportación
     * @throws NegocioException {@code PROHIBIDO} si el actor no es administrador de plataforma;
     *         {@code NO_ENCONTRADO} si el negocio no existe
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ArchivoExportacion exportar(long negocioId, UsuarioAutenticado actor) {
        exigirPlataforma(actor);
        Instant ahora = clock.instant();
        String slug = transaccionEscritura.execute(tx -> {
            List<String> filas = jdbc.queryForList(
                    "SELECT slug FROM public.negocio WHERE id = ?", String.class, negocioId);
            if (filas.isEmpty()) {
                throw noEncontrado();
            }
            jdbc.update("""
                    INSERT INTO public.auditoria_plataforma (actor_id, accion, negocio_id, objetivo_id, creado_en)
                    VALUES (?, 'EXPORTAR_NEGOCIO', ?, NULL, ?)
                    """, actor.id(), negocioId, Timestamp.from(ahora));
            return filas.getFirst();
        });

        ObjectNode documento = ejecutor.ejecutar(negocioId, () ->
                transaccionLecturaRepetible.execute(tx -> construirInstantanea(negocioId, ahora)));

        byte[] contenido = mapper.writeValueAsString(documento).getBytes(StandardCharsets.UTF_8);
        String fechaLima = TiempoNegocio.fechaLima(ahora).toString();
        String nombreArchivo = "negocio-" + slug + "-" + fechaLima + ".json";
        return new ArchivoExportacion(nombreArchivo, slug, contenido, documento);
    }

    private ObjectNode construirInstantanea(long negocioId, Instant ahora) {
        String versionEsquema = jdbc.queryForObject("""
                SELECT version FROM public.flyway_schema_history
                WHERE success = true AND version IS NOT NULL
                ORDER BY installed_rank DESC LIMIT 1
                """, String.class);

        List<ColumnaMeta> columnasNegocio = columnasDe("negocio");
        List<ObjectNode> filasNegocio = jdbc.query(
                "SELECT * FROM public.negocio WHERE id = ?",
                (rs, rowNum) -> mapearFila("negocio", columnasNegocio, rs, Set.of(), new TreeSet<>()),
                negocioId);
        if (filasNegocio.isEmpty()) {
            throw noEncontrado();
        }

        List<String> tablasConNegocio = descubrirTablasConNegocioId();
        Map<String, Set<String>> fkUsuariosPorTabla = descubrirColumnasFkUsuario();

        ObjectNode nodoTablas = JsonNodeFactory.instance.objectNode();
        Set<Long> idsUsuariosReferenciados = new TreeSet<>();

        for (String tabla : tablasConNegocio) {
            validarIdentificador(tabla);
            List<ColumnaMeta> columnas = columnasDe(tabla);
            String clausulaOrden = construirOrdenDeterminista(tabla, columnas);
            Set<String> columnasUsuario = fkUsuariosPorTabla.getOrDefault(tabla, Set.of());
            String consulta = "SELECT * FROM public.\"" + tabla + "\" WHERE negocio_id = ? ORDER BY " + clausulaOrden;
            List<ObjectNode> filas = jdbc.query(
                    consulta,
                    (rs, rowNum) -> mapearFila(tabla, columnas, rs, columnasUsuario, idsUsuariosReferenciados),
                    negocioId);
            ArrayNode arreglo = nodoTablas.putArray(tabla);
            for (ObjectNode fila : filas) {
                arreglo.add(fila);
            }
        }

        ArrayNode nodoUsuarios = JsonNodeFactory.instance.arrayNode();
        for (Long usuarioId : idsUsuariosReferenciados) {
            jdbc.query("SELECT id, correo FROM public.usuario WHERE id = ?", rs -> {
                ObjectNode u = nodoUsuarios.addObject();
                u.put("id", rs.getLong("id"));
                u.put("correo", rs.getString("correo"));
            }, usuarioId);
        }

        ObjectNode raiz = JsonNodeFactory.instance.objectNode();
        raiz.put("formato", FORMATO);
        raiz.put("exportadoEn", ahora.toString());
        raiz.put("versionEsquema", versionEsquema);
        raiz.set("negocio", filasNegocio.getFirst());
        raiz.set("tablas", nodoTablas);
        raiz.set("usuariosReferenciados", nodoUsuarios);
        return raiz;
    }

    private ObjectNode mapearFila(String tabla, List<ColumnaMeta> columnas, ResultSet rs,
            Set<String> columnasUsuario, Set<Long> idsUsuariosReferenciados) throws SQLException {
        ObjectNode nodo = JsonNodeFactory.instance.objectNode();
        for (ColumnaMeta col : columnas) {
            String nombre = col.nombre();
            if ("canal_whatsapp".equals(tabla) && "token_cifrado".equals(nombre)) {
                nodo.putNull(nombre);
                continue;
            }
            Object valor = rs.getObject(nombre);
            if (valor == null || rs.wasNull()) {
                nodo.putNull(nombre);
                continue;
            }
            if (columnasUsuario.contains(nombre)) {
                idsUsuariosReferenciados.add(rs.getLong(nombre));
            }
            ponerValorJson(nodo, col, rs, valor);
        }
        return nodo;
    }

    private void ponerValorJson(ObjectNode nodo, ColumnaMeta col, ResultSet rs, Object valor) throws SQLException {
        String nombre = col.nombre();
        switch (col.udtName()) {
            case "int8" -> nodo.put(nombre, rs.getLong(nombre));
            case "int4", "int2" -> nodo.put(nombre, rs.getInt(nombre));
            case "numeric" -> nodo.put(nombre, rs.getBigDecimal(nombre));
            case "bool" -> nodo.put(nombre, rs.getBoolean(nombre));
            case "timestamptz" -> nodo.put(nombre, aInstante(valor).toString());
            case "date" -> {
                if (valor instanceof java.sql.Date d) {
                    nodo.put(nombre, d.toLocalDate().toString());
                } else if (valor instanceof LocalDate ld) {
                    nodo.put(nombre, ld.toString());
                } else {
                    nodo.put(nombre, valor.toString());
                }
            }
            case "time" -> {
                if (valor instanceof java.sql.Time t) {
                    nodo.put(nombre, t.toLocalTime().toString());
                } else if (valor instanceof LocalTime lt) {
                    nodo.put(nombre, lt.toString());
                } else {
                    nodo.put(nombre, valor.toString());
                }
            }
            case "bytea" -> {
                byte[] bytes = rs.getBytes(nombre);
                nodo.put(nombre, Base64.getEncoder().encodeToString(bytes));
            }
            case "jsonb", "json" -> {
                String texto = rs.getString(nombre);
                JsonNode arbol = mapper.readTree(texto);
                nodo.set(nombre, arbol);
            }
            default -> nodo.put(nombre, rs.getString(nombre));
        }
    }

    private static Instant aInstante(Object valor) {
        if (valor instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (valor instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        if (valor instanceof Instant inst) {
            return inst;
        }
        return OffsetDateTime.parse(valor.toString()).toInstant();
    }

    private List<String> descubrirTablasConNegocioId() {
        return jdbc.queryForList("""
                SELECT c.table_name
                FROM information_schema.columns c
                JOIN information_schema.tables t
                  ON t.table_schema = c.table_schema AND t.table_name = c.table_name
                WHERE c.table_schema = 'public'
                  AND c.column_name = 'negocio_id'
                  AND t.table_type = 'BASE TABLE'
                ORDER BY c.table_name
                """, String.class).stream()
                .filter(tabla -> !TABLAS_TRANSITORIAS_EXCLUIDAS.contains(tabla))
                .toList();
    }

    private Map<String, Set<String>> descubrirColumnasFkUsuario() {
        Map<String, Set<String>> resultado = new HashMap<>();
        jdbc.query("""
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
                """, rs -> {
            String tabla = rs.getString("tabla");
            String columna = rs.getString("columna");
            resultado.computeIfAbsent(tabla, k -> new TreeSet<>()).add(columna);
        });
        return resultado;
    }

    private List<ColumnaMeta> columnasDe(String tabla) {
        validarIdentificador(tabla);
        return jdbc.query("""
                SELECT column_name, data_type, udt_name
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ?
                ORDER BY ordinal_position
                """,
                (rs, rowNum) -> new ColumnaMeta(
                        rs.getString("column_name"),
                        rs.getString("data_type"),
                        rs.getString("udt_name")),
                tabla);
    }

    private String construirOrdenDeterminista(String tabla, List<ColumnaMeta> columnas) {
        List<String> pk = jdbc.queryForList("""
                SELECT a.attname
                FROM pg_constraint f
                JOIN pg_class c ON c.oid = f.conrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN unnest(f.conkey) WITH ORDINALITY AS k(attnum, ord) ON true
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = k.attnum
                WHERE n.nspname = 'public' AND c.relname = ? AND f.contype = 'p'
                ORDER BY k.ord
                """, String.class, tabla);
        List<String> usar = pk.isEmpty()
                ? columnas.stream().map(ColumnaMeta::nombre).toList()
                : pk;
        List<String> partes = new ArrayList<>(usar.size());
        for (String col : usar) {
            validarIdentificador(col);
            partes.add("\"" + col + "\" ASC");
        }
        return String.join(", ", partes);
    }

    private static void validarIdentificador(String identificador) {
        if (identificador == null || !IDENTIFICADOR_SQL.matcher(identificador).matches()) {
            throw new IllegalStateException("Identificador SQL no válido: " + identificador);
        }
    }

    private static void exigirPlataforma(UsuarioAutenticado actor) {
        if (actor == null || actor.rolPlataforma() != RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO, "Se requiere administración de plataforma.");
        }
    }

    private static NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No se encontró el recurso de plataforma.");
    }

    private record ColumnaMeta(String nombre, String dataType, String udtName) {
    }
}
