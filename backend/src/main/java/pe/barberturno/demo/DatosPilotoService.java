package pe.barberturno.demo;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.audit.AccionAuditoria;
import pe.barberturno.audit.AuditoriaService;
import pe.barberturno.auth.PoliticaPassword;
import pe.barberturno.catalog.Servicio;
import pe.barberturno.catalog.ServicioRepository;
import pe.barberturno.common.config.ReglasNegocioService;
import pe.barberturno.common.tenancy.ProveedorNegocioActual;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.customers.Cliente;
import pe.barberturno.customers.ClienteRepository;
import pe.barberturno.notifications.NotificacionService;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.MembresiaRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.reservations.EstadoReserva;
import pe.barberturno.reservations.Reserva;
import pe.barberturno.reservations.ReservaRepository;
import pe.barberturno.scheduling.Barbero;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.scheduling.Bloqueo;
import pe.barberturno.scheduling.BloqueoRepository;
import pe.barberturno.scheduling.Jornada;
import pe.barberturno.scheduling.JornadaRepository;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Carga idempotente del escenario piloto local con dos negocios independientes:
 * Barbería Elegant ({@code elegant}) y Barbería Kusi ({@code kusi}), según V2-DA-152.
 * Todos los datos son ficticios, sin teléfonos ni correos reales de los negocios.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
@Profile("piloto & !prod")
public class DatosPilotoService {

    /** Identificador de ruta del primer negocio del piloto. */
    public static final String SLUG_ELEGANT = "elegant";

    /** Identificador de ruta del segundo negocio del piloto. */
    public static final String SLUG_KUSI = "kusi";

    /** Correo de la persona compartida: encargada en Elegant y barbera en Kusi. */
    public static final String CORREO_VALERIA = "valeria.compartida@ejemplo.test";

    /** Correo del cliente compartido con historiales separados en ambos negocios. */
    public static final String CORREO_DIEGO = "diego.compartido@ejemplo.test";

    private final EntityManager entidades;
    private final UsuarioRepository usuarios;
    private final MembresiaRepository membresias;
    private final ClienteRepository clientes;
    private final BarberoRepository barberos;
    private final ServicioRepository servicios;
    private final JornadaRepository jornadas;
    private final BloqueoRepository bloqueos;
    private final ReservaRepository reservas;
    private final AuditoriaService auditoria;
    private final NotificacionService avisos;
    private final ProveedorNegocioActual negocio;
    private final ReglasNegocioService reglas;
    private final PasswordEncoder passwords;
    private final Clock clock;

    /**
     * Recibe los repositorios y servicios necesarios para aprovisionar ambos negocios del piloto.
     *
     * @param entidades acceso transaccional para el alta idempotente de las filas de negocio
     * @param usuarios persistencia de cuentas globales ficticias
     * @param membresias pertenencias locales por negocio
     * @param clientes fichas locales de clientes bajo RLS
     * @param barberos perfiles profesionales y bloqueo de cupo
     * @param servicios catálogo independiente de cada negocio
     * @param jornadas horarios semanales de atención de lunes a sábado
     * @param bloqueos indisponibilidades puntuales de barberos
     * @param reservas citas históricas y futuras calculadas desde el reloj
     * @param auditoria trazabilidad transaccional RN-15
     * @param avisos notificaciones internas RN-15
     * @param negocio proveedor del ámbito explícito activo
     * @param reglas consulta del límite de barberos activos del negocio
     * @param passwords codificador BCrypt para la contraseña externa
     * @param clock reloj inyectado del servidor para todos los instantes
     */
    public DatosPilotoService(EntityManager entidades, UsuarioRepository usuarios,
            MembresiaRepository membresias, ClienteRepository clientes, BarberoRepository barberos,
            ServicioRepository servicios, JornadaRepository jornadas, BloqueoRepository bloqueos,
            ReservaRepository reservas, AuditoriaService auditoria, NotificacionService avisos,
            ProveedorNegocioActual negocio, ReglasNegocioService reglas, PasswordEncoder passwords,
            Clock clock) {
        this.entidades = entidades;
        this.usuarios = usuarios;
        this.membresias = membresias;
        this.clientes = clientes;
        this.barberos = barberos;
        this.servicios = servicios;
        this.jornadas = jornadas;
        this.bloqueos = bloqueos;
        this.reservas = reservas;
        this.auditoria = auditoria;
        this.avisos = avisos;
        this.negocio = negocio;
        this.reglas = reglas;
        this.passwords = passwords;
        this.clock = clock;
    }

    /**
     * Crea los negocios {@code elegant} y {@code kusi} y las cuentas globales ficticias si no existen.
     * Valida que la contraseña cumpla RN-25 sin exponerla nunca en mensajes ni registros.
     *
     * @param password contraseña externa {@code BT_PILOTO_PASSWORD}; nunca se registra
     * @throws IllegalStateException si la contraseña es nula o incumple la política RN-25
     */
    @Transactional
    public void preparar(String password) {
        if (password == null || !new PoliticaPassword().validar(password).isEmpty()) {
            throw new IllegalStateException("BT_PILOTO_PASSWORD debe cumplir RN-25.");
        }
        Instant ahora = clock.instant();
        entidades.createNativeQuery("""
                insert into negocio (slug, nombre, zona_horaria, horizonte_dias, confirmacion_manual, creado_en, actualizado_en)
                values ('elegant', 'Barbería Elegant', 'America/Lima', 30, false, :ahora, :ahora)
                on conflict (slug) do nothing
                """).setParameter("ahora", ahora).executeUpdate();
        // La suscripción PILOTO la crea el disparador negocio_suscripcion_inicial (V121, V2-DA-144).

        entidades.createNativeQuery("""
                insert into negocio (slug, nombre, zona_horaria, horizonte_dias, confirmacion_manual, creado_en, actualizado_en)
                values ('kusi', 'Barbería Kusi', 'America/Lima', 30, false, :ahora, :ahora)
                on conflict (slug) do nothing
                """).setParameter("ahora", ahora).executeUpdate();
        // La suscripción PILOTO la crea el disparador negocio_suscripcion_inicial (V121, V2-DA-144).

        String hash = passwords.encode(password);

        // Cuentas de Barbería Elegant
        cuenta("propietario.elegant@ejemplo.test", "Ricardo Mendoza (ficticio)", hash);
        cuenta("encargado.elegant@ejemplo.test", "Elena Castro (ficticia)", hash);
        cuenta("barbero1.elegant@ejemplo.test", "Carlos Flores (ficticio)", hash);
        cuenta("barbero2.elegant@ejemplo.test", "Miguel Quispe (ficticio)", hash);
        cuenta("cliente1.elegant@ejemplo.test", "Ana Torres (ficticia)", hash);
        cuenta("cliente2.elegant@ejemplo.test", "Luis Gómez (ficticio)", hash);
        cuenta("cliente3.elegant@ejemplo.test", "Sofía Medina (ficticia)", hash);
        cuenta("cliente4.elegant@ejemplo.test", "Jorge Chávez (ficticio)", hash);

        // Cuentas de Barbería Kusi
        cuenta("propietario.kusi@ejemplo.test", "Mateo Rojas (ficticio)", hash);
        cuenta("encargado.kusi@ejemplo.test", "Lucía Paredes (ficticia)", hash);
        cuenta("barbero1.kusi@ejemplo.test", "Andrés Huamaní (ficticio)", hash);
        cuenta("barbero2.kusi@ejemplo.test", "Rodrigo Salazar (ficticio)", hash);
        cuenta("cliente1.kusi@ejemplo.test", "Camila Vargas (ficticia)", hash);
        cuenta("cliente2.kusi@ejemplo.test", "Sebastián Soto (ficticio)", hash);
        cuenta("cliente3.kusi@ejemplo.test", "Mariana Cáceres (ficticia)", hash);
        cuenta("cliente4.kusi@ejemplo.test", "Joaquín Palomino (ficticio)", hash);

        // Cuentas compartidas entre ambos negocios
        cuenta(CORREO_VALERIA, "Valeria Quispe (ficticia)", hash);
        cuenta(CORREO_DIEGO, "Diego Huamán (ficticio)", hash);
    }

    /**
     * Completa de forma idempotente el equipo, clientes, servicios, jornadas, bloqueo y reservas
     * de Barbería Elegant dentro de su contexto transaccional.
     *
     * @throws IllegalStateException si falta el contexto de negocio, las cuentas o el cupo de barberos
     */
    @Transactional
    public void completarElegant() {
        long id = negocio.negocioActual().orElseThrow();
        membresias.bloquearPropietarios(id);
        barberos.bloquearLimiteActivos(id);

        Usuario propietario = obtener("propietario.elegant@ejemplo.test");
        Usuario encargado = obtener("encargado.elegant@ejemplo.test");
        Usuario valeria = obtener(CORREO_VALERIA);
        Usuario barbero1Usuario = obtener("barbero1.elegant@ejemplo.test");
        Usuario barbero2Usuario = obtener("barbero2.elegant@ejemplo.test");

        miembro(id, propietario, RolNegocio.PROPIETARIO);
        miembro(id, encargado, RolNegocio.ENCARGADO);
        miembro(id, valeria, RolNegocio.ENCARGADO);
        miembro(id, barbero1Usuario, RolNegocio.BARBERO);
        miembro(id, barbero2Usuario, RolNegocio.BARBERO);

        Usuario cliente1 = obtener("cliente1.elegant@ejemplo.test");
        Usuario cliente2 = obtener("cliente2.elegant@ejemplo.test");
        Usuario cliente3 = obtener("cliente3.elegant@ejemplo.test");
        Usuario cliente4 = obtener("cliente4.elegant@ejemplo.test");
        Usuario diego = obtener(CORREO_DIEGO);

        Cliente ficha1 = ficha(cliente1);
        Cliente ficha2 = ficha(cliente2);
        Cliente ficha3 = ficha(cliente3);
        Cliente ficha4 = ficha(cliente4);
        Cliente fichaDiego = ficha(diego);

        Barbero b1 = perfil(id, barbero1Usuario, "Cortes clásicos y navaja (ficticio)",
                LocalTime.of(9, 0), LocalTime.of(13, 0), LocalTime.of(14, 0), LocalTime.of(19, 0));
        Barbero b2 = perfil(id, barbero2Usuario, "Degradados y perfilado de barba (ficticio)",
                LocalTime.of(9, 0), LocalTime.of(13, 0), LocalTime.of(14, 0), LocalTime.of(19, 0));

        Servicio s1 = servicio(id, "Perfilado de barba Elegant",
                "Diseño y ritual de barba con toalla caliente (ficticio)", (short) 20, "18.00");
        Servicio s2 = servicio(id, "Corte clásico Elegant",
                "Corte tradicional a tijera y máquina con acabado (ficticio)", (short) 30, "25.00");
        Servicio s3 = servicio(id, "Corte degradado Elegant",
                "Degradado moderno con navaja y peinado (ficticio)", (short) 40, "35.00");
        Servicio s4 = servicio(id, "Corte y barba Elegant",
                "Servicio completo de corte clásico y perfilado de barba (ficticio)", (short) 50, "45.00");

        for (Cliente f : List.of(ficha1, ficha2, ficha3, ficha4, fichaDiego)) {
            clientes.bloquearPorId(f.getId()).orElseThrow();
        }
        barberos.bloquearPorIds(List.of(b1.getId(), b2.getId()));

        LocalDate hoy = TiempoNegocio.fechaLima(clock.instant());
        LocalDate pasado3 = diaHabilAnterior(hoy, 3);
        LocalDate pasado2 = diaHabilAnterior(hoy, 2);
        LocalDate pasado1 = diaHabilAnterior(hoy, 1);
        LocalDate futuro1 = diaHabilPosterior(hoy, 1);
        LocalDate futuro2 = diaHabilPosterior(hoy, 2);
        LocalDate futuro3 = diaHabilPosterior(hoy, 3);

        if (bloqueos.count() == 0) {
            bloqueos.saveAndFlush(new Bloqueo(b1,
                    instanteLima(futuro3, LocalTime.of(16, 0)),
                    instanteLima(futuro3, LocalTime.of(17, 0)),
                    "Mantenimiento de herramientas (ficticio)", propietario, clock.instant()));
        }

        if (reservas.count() == 0) {
            importarReserva(ficha1, cliente1, b1, s2, instanteLima(pasado3, LocalTime.of(10, 0)),
                    EstadoReserva.COMPLETADA);
            importarReserva(ficha2, cliente2, b1, s1, instanteLima(pasado2, LocalTime.of(11, 0)),
                    EstadoReserva.CANCELADA);
            importarReserva(ficha3, cliente3, b2, s3, instanteLima(pasado1, LocalTime.of(15, 0)),
                    EstadoReserva.NO_ASISTIO);
            importarReserva(fichaDiego, diego, b1, s2, instanteLima(futuro1, LocalTime.of(10, 0)),
                    EstadoReserva.CONFIRMADA);
            importarReserva(ficha4, cliente4, b2, s4, instanteLima(futuro2, LocalTime.of(11, 0)),
                    EstadoReserva.CONFIRMADA);
        }
    }

    /**
     * Completa de forma idempotente el equipo, clientes, servicios, jornadas, bloqueo y reservas
     * de Barbería Kusi dentro de su contexto transaccional.
     *
     * @throws IllegalStateException si falta el contexto de negocio, las cuentas o el cupo de barberos
     */
    @Transactional
    public void completarKusi() {
        long id = negocio.negocioActual().orElseThrow();
        membresias.bloquearPropietarios(id);
        barberos.bloquearLimiteActivos(id);

        Usuario propietario = obtener("propietario.kusi@ejemplo.test");
        Usuario encargado = obtener("encargado.kusi@ejemplo.test");
        Usuario barbero1Usuario = obtener("barbero1.kusi@ejemplo.test");
        Usuario barbero2Usuario = obtener("barbero2.kusi@ejemplo.test");
        Usuario valeria = obtener(CORREO_VALERIA);

        miembro(id, propietario, RolNegocio.PROPIETARIO);
        miembro(id, encargado, RolNegocio.ENCARGADO);
        miembro(id, barbero1Usuario, RolNegocio.BARBERO);
        miembro(id, barbero2Usuario, RolNegocio.BARBERO);
        miembro(id, valeria, RolNegocio.BARBERO);

        Usuario cliente1 = obtener("cliente1.kusi@ejemplo.test");
        Usuario cliente2 = obtener("cliente2.kusi@ejemplo.test");
        Usuario cliente3 = obtener("cliente3.kusi@ejemplo.test");
        Usuario cliente4 = obtener("cliente4.kusi@ejemplo.test");
        Usuario diego = obtener(CORREO_DIEGO);

        Cliente ficha1 = ficha(cliente1);
        Cliente ficha2 = ficha(cliente2);
        Cliente ficha3 = ficha(cliente3);
        Cliente ficha4 = ficha(cliente4);
        Cliente fichaDiego = ficha(diego);

        Barbero b1 = perfil(id, barbero1Usuario, "Estilismo urbano y tijera (ficticio)",
                LocalTime.of(10, 0), LocalTime.of(14, 0), LocalTime.of(15, 0), LocalTime.of(20, 0));
        Barbero b2 = perfil(id, barbero2Usuario, "Ritual de barba y cuidado facial (ficticio)",
                LocalTime.of(10, 0), LocalTime.of(14, 0), LocalTime.of(15, 0), LocalTime.of(20, 0));
        Barbero bValeria = perfil(id, valeria, "Cortes modernos y diseño capilar (ficticio)",
                LocalTime.of(10, 0), LocalTime.of(14, 0), LocalTime.of(15, 0), LocalTime.of(20, 0));

        Servicio s1 = servicio(id, "Retoque de contornos Kusi",
                "Limpieza rápida de patillas y nuca con navaja (ficticio)", (short) 10, "15.00");
        Servicio s2 = servicio(id, "Corte urbano Kusi",
                "Corte personalizado con lavado capilar y peinado (ficticio)", (short) 60, "32.00");
        Servicio s3 = servicio(id, "Ritual de barba y facial Kusi",
                "Vaporización, exfoliación y perfilado completo (ficticio)", (short) 70, "42.00");
        Servicio s4 = servicio(id, "Servicio integral Kusi",
                "Corte urbano, ritual de barba e hidratación capilar (ficticio)", (short) 80, "52.00");

        for (Cliente f : List.of(ficha1, ficha2, ficha3, ficha4, fichaDiego)) {
            clientes.bloquearPorId(f.getId()).orElseThrow();
        }
        barberos.bloquearPorIds(List.of(b1.getId(), b2.getId(), bValeria.getId()));

        LocalDate hoy = TiempoNegocio.fechaLima(clock.instant());
        LocalDate pasado3 = diaHabilAnterior(hoy, 3);
        LocalDate pasado2 = diaHabilAnterior(hoy, 2);
        LocalDate pasado1 = diaHabilAnterior(hoy, 1);
        LocalDate futuro1 = diaHabilPosterior(hoy, 1);
        LocalDate futuro2 = diaHabilPosterior(hoy, 2);
        LocalDate futuro3 = diaHabilPosterior(hoy, 3);

        if (bloqueos.count() == 0) {
            bloqueos.saveAndFlush(new Bloqueo(b1,
                    instanteLima(futuro3, LocalTime.of(17, 0)),
                    instanteLima(futuro3, LocalTime.of(18, 0)),
                    "Capacitación interna (ficticio)", propietario, clock.instant()));
        }

        if (reservas.count() == 0) {
            importarReserva(ficha1, cliente1, b1, s2, instanteLima(pasado3, LocalTime.of(11, 0)),
                    EstadoReserva.COMPLETADA);
            importarReserva(ficha2, cliente2, b2, s1, instanteLima(pasado2, LocalTime.of(12, 0)),
                    EstadoReserva.CANCELADA);
            importarReserva(ficha3, cliente3, bValeria, s3, instanteLima(pasado1, LocalTime.of(16, 0)),
                    EstadoReserva.NO_ASISTIO);
            importarReserva(fichaDiego, diego, bValeria, s2, instanteLima(futuro1, LocalTime.of(11, 0)),
                    EstadoReserva.CONFIRMADA);
            importarReserva(ficha4, cliente4, b1, s4, instanteLima(futuro2, LocalTime.of(15, 0)),
                    EstadoReserva.CONFIRMADA);
        }
    }

    private void cuenta(String correo, String nombre, String hash) {
        if (usuarios.findByCorreo(correo).isPresent()) {
            return;
        }
        Instant ahora = clock.instant();
        usuarios.saveAndFlush(new Usuario(nombre, correo, null, hash, Rol.BARBERO, ahora, ahora));
    }

    private Usuario obtener(String correo) {
        return usuarios.findByCorreo(correo).orElseThrow();
    }

    private void miembro(long negocioId, Usuario usuario, RolNegocio rol) {
        if (membresias.findByNegocioIdAndUsuarioId(negocioId, usuario.getId()).isEmpty()) {
            membresias.save(new Membresia(negocioId, usuario.getId(), rol, clock.instant()));
        }
    }

    private Cliente ficha(Usuario usuario) {
        return clientes.findByUsuarioId(usuario.getId())
                .orElseGet(() -> clientes.saveAndFlush(new Cliente(usuario, clock.instant())));
    }

    private Barbero perfil(long negocioId, Usuario usuario, String especialidad,
            LocalTime mananaInicio, LocalTime mananaFin, LocalTime tardeInicio, LocalTime tardeFin) {
        var existenteId = barberos.buscarIdPorUsuario(usuario.getId());
        if (existenteId.isPresent()) {
            return barberos.findById(existenteId.get()).orElseThrow();
        }
        if (barberos.countByActivoTrue(negocioId) >= reglas.limiteBarberosActivos()) {
            throw new IllegalStateException("El escenario piloto necesita cupo para un barbero adicional.");
        }
        Barbero creado = barberos.saveAndFlush(new Barbero(usuario, especialidad, clock.instant()));
        barberos.bloquearPorIds(List.of(creado.getId()));
        for (short dia = 1; dia <= 6; dia++) {
            jornadas.save(new Jornada(creado, dia, mananaInicio, mananaFin));
            jornadas.save(new Jornada(creado, dia, tardeInicio, tardeFin));
        }
        return creado;
    }

    private Servicio servicio(long negocioId, String nombre, String descripcion, short duracion, String precio) {
        return servicios.buscarPorNombre(negocioId, nombre)
                .orElseGet(() -> servicios.saveAndFlush(
                        new Servicio(nombre, descripcion, duracion, new BigDecimal(precio), clock.instant())));
    }

    private void importarReserva(Cliente ficha, Usuario clienteUsuario, Barbero barbero, Servicio servicio,
            Instant inicio, EstadoReserva estado) {
        Instant ahora = clock.instant();
        Reserva reserva = reservas.saveAndFlush(
                new Reserva(ficha, barbero, servicio, inicio, estado, clienteUsuario, ahora));
        auditoria.registrarCambio(reserva, clienteUsuario, AccionAuditoria.CREAR, null, null,
                Map.of("inicio", TiempoNegocio.aLima(reserva.getInicio()).toString(),
                        "fin", TiempoNegocio.aLima(reserva.getFin()).toString(),
                        "barberoId", barbero.getId(),
                        "servicioId", servicio.getId(),
                        "estado", estado.name()),
                "Carga inicial del escenario piloto (ficticio)", false);
        String mensaje = "Reserva BT-" + reserva.getId() + " registrada en el escenario piloto (ficticio).";
        avisos.notificar(clienteUsuario, reserva, AccionAuditoria.CREAR, mensaje);
        avisos.notificar(barbero.getUsuario(), reserva, AccionAuditoria.CREAR, mensaje);
    }

    private static LocalDate diaHabilAnterior(LocalDate base, int diasHabiles) {
        LocalDate cursor = base;
        int restantes = diasHabiles;
        while (restantes > 0) {
            cursor = cursor.minusDays(1);
            if (cursor.getDayOfWeek() != DayOfWeek.SUNDAY) {
                restantes--;
            }
        }
        return cursor;
    }

    private static LocalDate diaHabilPosterior(LocalDate base, int diasHabiles) {
        LocalDate cursor = base;
        int restantes = diasHabiles;
        while (restantes > 0) {
            cursor = cursor.plusDays(1);
            if (cursor.getDayOfWeek() != DayOfWeek.SUNDAY) {
                restantes--;
            }
        }
        return cursor;
    }

    private static Instant instanteLima(LocalDate fecha, LocalTime hora) {
        return fecha.atTime(hora).atZone(TiempoNegocio.ZONA).toInstant();
    }
}
