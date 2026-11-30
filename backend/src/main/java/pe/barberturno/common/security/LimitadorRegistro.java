package pe.barberturno.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limitador en memoria de intentos de registro por ventanas fijas (V2-DA-155 y V2-DA-156).
 * Evalúa cuatro capas independientes: IP (15 minutos y 24 horas), correo normalizado en SHA-256 (1 hora),
 * cuenta autenticada para nuevos negocios (24 horas) y tope global de altas (1 hora).
 * Acota la memoria a un máximo configurable de claves; cuando se alcanza, purga las claves vencidas
 * y, si sigue lleno, rechaza el intento como la capa global sin exponer datos personales en los registros.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
public class LimitadorRegistro {

    private static final Logger LOG = LoggerFactory.getLogger(LimitadorRegistro.class);

    private static final Duration VENTANA_15M = Duration.ofMinutes(15);
    private static final Duration VENTANA_1H = Duration.ofHours(1);
    private static final Duration VENTANA_24H = Duration.ofHours(24);

    private final Clock clock;
    private final int maxIp15Min;
    private final int maxIp24H;
    private final int maxCorreo1H;
    private final int maxGlobal1H;
    private final int maxCuenta24H;
    private final int maxClaves;

    private final Map<String, EntradaClave> claves = new LinkedHashMap<>();
    private EntradaVentana ventanaGlobal;
    private Instant proximaPurga;

    /**
     * Construye el limitador con los valores por defecto aprobados en V2-DA-155.
     *
     * @param clock reloj de negocio para evaluar el inicio y vencimiento de cada ventana
     */
    public LimitadorRegistro(Clock clock) {
        this(clock, 5, 20, 3, 60, 3, 50000);
    }

    /**
     * Construye el limitador inyectando el reloj y los umbrales configurables de cada capa.
     *
     * @param clock reloj de negocio no nulo
     * @param maxIp15Min máximo de intentos por IP en una ventana fija de 15 minutos
     * @param maxIp24H máximo de intentos por IP en una ventana fija de 24 horas
     * @param maxCorreo1H máximo de intentos por correo normalizado en una ventana fija de 1 hora
     * @param maxGlobal1H máximo global de intentos de alta en una ventana fija de 1 hora
     * @param maxCuenta24H máximo de intentos de creación de negocio por cuenta en 24 horas
     * @param maxClaves capacidad máxima del mapa de claves en memoria antes de purgar o rechazar
     * @throws IllegalArgumentException si algún límite es menor o igual a cero
     */
    @Autowired
    public LimitadorRegistro(
            Clock clock,
            @Value("${barberturno.seguridad.limite-registro.ip-15min:5}") int maxIp15Min,
            @Value("${barberturno.seguridad.limite-registro.ip-24h:20}") int maxIp24H,
            @Value("${barberturno.seguridad.limite-registro.correo-1h:3}") int maxCorreo1H,
            @Value("${barberturno.seguridad.limite-registro.global-1h:60}") int maxGlobal1H,
            @Value("${barberturno.seguridad.limite-registro.cuenta-24h:3}") int maxCuenta24H,
            @Value("${barberturno.seguridad.limite-registro.max-claves:50000}") int maxClaves) {
        this.clock = Objects.requireNonNull(clock, "clock");
        if (maxIp15Min <= 0 || maxIp24H <= 0 || maxCorreo1H <= 0
                || maxGlobal1H <= 0 || maxCuenta24H <= 0 || maxClaves <= 0) {
            throw new IllegalArgumentException("Todos los límites de registro deben ser positivos.");
        }
        this.maxIp15Min = maxIp15Min;
        this.maxIp24H = maxIp24H;
        this.maxCorreo1H = maxCorreo1H;
        this.maxGlobal1H = maxGlobal1H;
        this.maxCuenta24H = maxCuenta24H;
        this.maxClaves = maxClaves;
    }

    /**
     * Comprueba y contabiliza un intento de registro para la dirección IP de origen en sus ventanas de 15 minutos y 24 horas.
     *
     * @param ip dirección remota resuelta de la petición HTTP
     * @throws LimiteRegistroException si la IP alcanzó el tope de 15 minutos, el de 24 horas o si el mapa de claves está lleno
     */
    public synchronized void comprobarIp(String ip) {
        String normalizada = ip == null || ip.isBlank() ? "desconocida" : ip.strip();
        String hash = sha256Hex(normalizada);
        String clave = "ip:" + hash;
        Instant ahora = clock.instant();

        EntradaClave existente = claves.get(clave);
        EntradaIp entrada;
        if (existente instanceof EntradaIp ipExistente) {
            entrada = ipExistente;
            if (!ahora.isBefore(entrada.vence24h)) {
                entrada.vence24h = ahora.plus(VENTANA_24H);
                entrada.intentos24h = 0;
            }
            if (!ahora.isBefore(entrada.vence15m)) {
                entrada.vence15m = ahora.plus(VENTANA_15M);
                entrada.intentos15m = 0;
            }
        } else {
            asegurarCapacidad(ahora);
            entrada = new EntradaIp(ahora.plus(VENTANA_15M), ahora.plus(VENTANA_24H));
            claves.put(clave, entrada);
        }

        if (entrada.intentos24h >= maxIp24H) {
            long espera = segundosRestantes(ahora, entrada.vence24h);
            LOG.warn("Límite de intentos de registro superado: capa=IP_24H, resumen={}.", resumenHash(hash));
            throw new LimiteRegistroException(espera);
        }
        if (entrada.intentos15m >= maxIp15Min) {
            long espera = segundosRestantes(ahora, entrada.vence15m);
            LOG.warn("Límite de intentos de registro superado: capa=IP_15M, resumen={}.", resumenHash(hash));
            throw new LimiteRegistroException(espera);
        }

        entrada.intentos15m++;
        entrada.intentos24h++;
    }

    /**
     * Comprueba la IP y el tope global de forma atómica y solo consume ambos si los dos admiten el intento:
     * un rechazo por IP no gasta cupo global y un global agotado no reserva claves (revisión Codex 178/179).
     * @param ip dirección remota ya resuelta por la estrategia de cabeceras reenviadas
     * @throws LimiteRegistroException si se agotó el tope global, el de la IP o el mapa de claves
     */
    public synchronized void comprobarIpYGlobal(String ip) {
        Instant ahora = clock.instant();
        if (ventanaGlobal == null || !ahora.isBefore(ventanaGlobal.venceEn)) {
            ventanaGlobal = new EntradaVentana(ahora.plus(VENTANA_1H));
        }
        if (ventanaGlobal.intentos >= maxGlobal1H) {
            LOG.warn("Límite de intentos de registro superado: capa=GLOBAL, resumen=1h.");
            throw new LimiteRegistroException(segundosRestantes(ahora, ventanaGlobal.venceEn));
        }
        String normalizada = ip == null || ip.isBlank() ? "desconocida" : ip.strip();
        String hash = sha256Hex(normalizada);
        String clave = "ip:" + hash;
        EntradaIp entrada = claves.get(clave) instanceof EntradaIp existente ? existente : null;
        if (entrada != null) {
            if (!ahora.isBefore(entrada.vence24h)) {
                entrada.vence24h = ahora.plus(VENTANA_24H);
                entrada.intentos24h = 0;
            }
            if (!ahora.isBefore(entrada.vence15m)) {
                entrada.vence15m = ahora.plus(VENTANA_15M);
                entrada.intentos15m = 0;
            }
            if (entrada.intentos24h >= maxIp24H) {
                LOG.warn("Límite de intentos de registro superado: capa=IP_24H, resumen={}.", resumenHash(hash));
                throw new LimiteRegistroException(segundosRestantes(ahora, entrada.vence24h));
            }
            if (entrada.intentos15m >= maxIp15Min) {
                LOG.warn("Límite de intentos de registro superado: capa=IP_15M, resumen={}.", resumenHash(hash));
                throw new LimiteRegistroException(segundosRestantes(ahora, entrada.vence15m));
            }
        } else {
            asegurarCapacidad(ahora);
            entrada = new EntradaIp(ahora.plus(VENTANA_15M), ahora.plus(VENTANA_24H));
            claves.put(clave, entrada);
        }
        entrada.intentos15m++;
        entrada.intentos24h++;
        ventanaGlobal.intentos++;
    }

    /**
     * Comprueba y contabiliza un intento de registro para el correo electrónico indicado en una ventana fija de 1 hora.
     * Normaliza el correo en minúsculas y sin espacios, y guarda exclusivamente su resumen SHA-256 en memoria.
     *
     * @param correo dirección de correo electrónico solicitada en el registro
     * @throws LimiteRegistroException si el correo alcanzó el límite por hora o si el mapa de claves está lleno
     */
    public synchronized void comprobarCorreo(String correo) {
        String normalizado = normalizarCorreo(correo);
        String hash = sha256Hex(normalizado);
        String clave = "correo:" + hash;
        comprobarVentanaSimple("CORREO", clave, resumenHash(hash), VENTANA_1H, maxCorreo1H);
    }

    /**
     * Comprueba y contabiliza un intento de creación de negocio adicional para la cuenta autenticada en una ventana de 24 horas.
     *
     * @param usuarioId identificador de la cuenta autenticada que solicita crear el negocio
     * @throws LimiteRegistroException si la cuenta alcanzó el límite en 24 horas o si el mapa de claves está lleno
     */
    public synchronized void comprobarCuenta(long usuarioId) {
        String hash = sha256Hex(Long.toString(usuarioId));
        String clave = "cuenta:" + usuarioId;
        comprobarVentanaSimple("CUENTA", clave, resumenHash(hash), VENTANA_24H, maxCuenta24H);
    }

    /**
     * Comprueba y contabiliza un intento en la capa global de registros dentro de una ventana fija de 1 hora.
     *
     * @throws LimiteRegistroException si se alcanzó el tope global de altas por hora
     */
    public synchronized void comprobarGlobal() {
        Instant ahora = clock.instant();
        if (ventanaGlobal == null || !ahora.isBefore(ventanaGlobal.venceEn)) {
            ventanaGlobal = new EntradaVentana(ahora.plus(VENTANA_1H));
        }
        if (ventanaGlobal.intentos >= maxGlobal1H) {
            long espera = segundosRestantes(ahora, ventanaGlobal.venceEn);
            LOG.warn("Límite de intentos de registro superado: capa=GLOBAL, resumen=1h.");
            throw new LimiteRegistroException(espera);
        }
        ventanaGlobal.intentos++;
    }

    /**
     * Vacía todas las ventanas por clave y el contador global en memoria.
     * Método reservado exclusivamente para reiniciar el estado del limitador entre pruebas automatizadas.
     */
    public synchronized void reiniciar() {
        claves.clear();
        ventanaGlobal = null;
        proximaPurga = null;
    }

    private void comprobarVentanaSimple(String capa, String clave, String resumen, Duration duracion, int maximo) {
        Instant ahora = clock.instant();
        EntradaClave existente = claves.get(clave);
        EntradaVentana entrada;
        if (existente instanceof EntradaVentana ventanaExistente) {
            entrada = ventanaExistente;
            if (!ahora.isBefore(entrada.venceEn)) {
                entrada.venceEn = ahora.plus(duracion);
                entrada.intentos = 0;
            }
        } else {
            asegurarCapacidad(ahora);
            entrada = new EntradaVentana(ahora.plus(duracion));
            claves.put(clave, entrada);
        }

        if (entrada.intentos >= maximo) {
            long espera = segundosRestantes(ahora, entrada.venceEn);
            LOG.warn("Límite de intentos de registro superado: capa={}, resumen={}.", capa, resumen);
            throw new LimiteRegistroException(espera);
        }
        entrada.intentos++;
    }

    /**
     * Número de claves vigentes o pendientes de purga; solo para comprobar en pruebas que el mapa no crece.
     * @return cantidad de claves de IP, correo y cuenta guardadas
     */
    synchronized int clavesRegistradas() {
        return claves.size();
    }

    private void asegurarCapacidad(Instant ahora) {
        if (claves.size() < maxClaves) {
            return;
        }
        // Purga amortizada: con el mapa lleno se recorre como mucho una vez por minuto (revisión Codex 178-1).
        if (proximaPurga == null || !ahora.isBefore(proximaPurga)) {
            claves.entrySet().removeIf(entry -> entry.getValue().vencida(ahora));
            proximaPurga = ahora.plus(Duration.ofMinutes(1));
        }
        if (claves.size() >= maxClaves) {
            long espera = ventanaGlobal != null && ahora.isBefore(ventanaGlobal.venceEn)
                    ? segundosRestantes(ahora, ventanaGlobal.venceEn)
                    : VENTANA_1H.toSeconds();
            LOG.warn("Límite de intentos de registro superado: capa=GLOBAL, resumen=max-claves.");
            throw new LimiteRegistroException(espera);
        }
    }

    private static String normalizarCorreo(String correo) {
        if (correo == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(correo.length());
        for (int i = 0; i < correo.length(); i++) {
            char c = correo.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static String sha256Hex(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible.", e);
        }
    }

    private static String resumenHash(String hashHex) {
        return hashHex.length() <= 8 ? hashHex : hashHex.substring(0, 8);
    }

    private static long segundosRestantes(Instant ahora, Instant venceEn) {
        Duration restante = Duration.between(ahora, venceEn);
        if (restante.isNegative() || restante.isZero()) {
            return 1L;
        }
        long segundos = restante.getSeconds();
        if (restante.getNano() > 0) {
            segundos++;
        }
        return Math.max(1L, segundos);
    }

    private sealed interface EntradaClave permits EntradaVentana, EntradaIp {
        boolean vencida(Instant ahora);
    }

    private static final class EntradaVentana implements EntradaClave {
        private Instant venceEn;
        private int intentos;

        private EntradaVentana(Instant venceEn) {
            this.venceEn = venceEn;
        }

        @Override
        public boolean vencida(Instant ahora) {
            return !ahora.isBefore(venceEn);
        }
    }

    private static final class EntradaIp implements EntradaClave {
        private Instant vence15m;
        private Instant vence24h;
        private int intentos15m;
        private int intentos24h;

        private EntradaIp(Instant vence15m, Instant vence24h) {
            this.vence15m = vence15m;
            this.vence24h = vence24h;
        }

        @Override
        public boolean vencida(Instant ahora) {
            return !ahora.isBefore(vence24h);
        }
    }
}
