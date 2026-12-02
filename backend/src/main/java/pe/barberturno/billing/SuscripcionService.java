package pe.barberturno.billing;

import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.billing.dto.*;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.users.UsuarioRepository;

/**
 * Gestiona el ciclo de suscripciones y pagos manuales con consultas globales acotadas por negocio.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class SuscripcionService {
    private final EntityManager entidades;
    private final UsuarioRepository usuarios;
    private final Clock clock;
    private final int diasPrueba;
    private final int diasGracia;
    private final boolean registroAbierto;
    private final BarberoRepository barberos;
    private final EjecutorEnNegocio ejecutor;
    private final TransactionTemplate transaccion;

    /**
     * Recibe persistencia de plataforma, reloj y duraciones comerciales configurables.
     * @param entidades consultas transaccionales con negocio explícito
     * @param usuarios bloqueo de la cuenta propietaria antes de aplicar la regla de una prueba por cuenta
     * @param clock fuente única del tiempo
     * @param diasPrueba duración exacta de prueba en días de 24 horas
     * @param diasGracia duración de gracia posterior a un periodo pagado
     * @param registroAbierto si se publica el alta pública de dueños en el catálogo de planes
     * @param barberos cerrojo compartido y conteo de profesionales bajo RLS
     * @param ejecutor delimita el negocio administrado antes de abrir la transacción
     * @param gestor gestor que instala el contexto RLS en la transacción comercial
     */
    public SuscripcionService(EntityManager entidades, UsuarioRepository usuarios, Clock clock,
            @Value("${barberturno.saas.dias-prueba:7}") int diasPrueba,
            @Value("${barberturno.saas.dias-gracia:3}") int diasGracia,
            @Value("${barberturno.saas.registro-abierto:false}") boolean registroAbierto,
            BarberoRepository barberos, EjecutorEnNegocio ejecutor, PlatformTransactionManager gestor) {
        this.entidades = entidades;
        this.usuarios = usuarios;
        this.clock = clock;
        this.diasPrueba = diasPrueba;
        this.diasGracia = diasGracia;
        this.registroAbierto = registroAbierto;
        this.barberos = barberos;
        this.ejecutor = ejecutor;
        this.transaccion = new TransactionTemplate(gestor);
    }

    /**
     * Devuelve el estado efectivo del único negocio explícitamente indicado.
     * @param negocioId negocio resuelto por ruta/contexto
     * @return estado y propiedades públicas de su plan
     * @throws NegocioException con 404 si no existe la suscripción
     */
    @Transactional(readOnly = true)
    public SuscripcionDto consultar(long negocioId) {
        return dto(leer(negocioId));
    }

    /**
     * Devuelve la suscripción y pagos sin permitir que una identidad de negocio lea datos ajenos.
     * @param negocioId negocio indicado por la ruta de plataforma
     * @param actor administrador global revalidado
     * @return estado actual y pagos ordenados del negocio solicitado
     * @throws NegocioException con 403 sin rol global o 404 si no existe
     */
    @Transactional(readOnly = true)
    public SuscripcionPlataformaDto consultarPlataforma(long negocioId, UsuarioAutenticado actor) {
        exigirPlataforma(actor);
        var registro = leer(negocioId);
        var filas = entidades.createNativeQuery("""
                select id, plan, meses, monto_centimos, moneda, periodo_inicio, periodo_fin, medio, referencia, registrado_en
                from pago_suscripcion where negocio_id=:negocio order by registrado_en desc, id desc
                """, Object[].class).setParameter("negocio", negocioId).getResultList();
        List<PagoSuscripcionDto> pagos = ((List<?>) filas).stream().map(fila -> pago((Object[]) fila)).toList();
        var estado = dto(registro);
        return new SuscripcionPlataformaDto(estado.plan(), estado.modalidad(), estado.estado(), estado.operativa(),
                estado.pruebaFin(), estado.periodoFin(), estado.graciaFin(), estado.cancelada(),
                estado.diasRestantes(), estado.limiteBarberos(), estado.funciones(), pagos);
    }

    /**
     * Inicia una única prueba PLUS de siete días en un negocio piloto y registra auditoría.
     * La cuenta propietaria se usa para aplicar la regla de una prueba por identidad.
     * Delimita RLS y toma cupo 141414 antes de suscripción y cuenta; valida el cupo PLUS antes de escribir.
     * @param negocioId negocio piloto de plataforma
     * @param actor administrador global que solicita la operación
     * @return estado de la prueba recién iniciada
     * @throws NegocioException con 403 sin permiso, 404 si no existe, o 409 si ya no es PILOTO o
     * la cuenta propietaria ya consumió una prueba; 422 si los activos exceden el cupo efectivo PLUS
     */
    @Transactional(propagation = Propagation.NEVER)
    public SuscripcionDto iniciarPrueba(long negocioId, UsuarioAutenticado actor) {
        exigirPlataforma(actor);
        return enNegocio(negocioId, () -> iniciarPruebaEnNegocio(negocioId, actor));
    }

    private SuscripcionDto iniciarPruebaEnNegocio(long negocioId, UsuarioAutenticado actor) {
        barberos.bloquearLimiteActivos(negocioId);
        var actual = bloquear(negocioId);
        if (actual.modalidad != Modalidad.PILOTO) {
            throw new NegocioException(ErrorCodigo.CONFLICTO, "La prueba solo puede iniciarse desde un negocio piloto.");
        }
        var propietarios = entidades.createNativeQuery("""
                select usuario_id from membresia
                where negocio_id=:negocio and rol='PROPIETARIO' and estado='ACTIVA'
                order by usuario_id
                """, Long.class).setParameter("negocio", negocioId).getResultList();
        if (propietarios.isEmpty()) {
            throw new NegocioException(ErrorCodigo.CONFLICTO, "El negocio no tiene propietario activo.");
        }
        long propietario = ((Number) propietarios.getFirst()).longValue();
        usuarios.bloquearPorId(propietario).orElseThrow(this::noEncontrado);
        boolean usada = !entidades.createNativeQuery("""
                select negocio_id from suscripcion
                where prueba_por=:usuario
                """, Long.class).setParameter("usuario", propietario).getResultList().isEmpty();
        if (usada) throw pruebaYaUsada();
        exigirCupo(negocioId, Plan.PLUS);
        Instant ahora = clock.instant();
        Instant fin = ahora.plus(Duration.ofDays(diasPrueba));
        entidades.createNativeQuery("""
                update suscripcion set plan='PLUS', modalidad='PRUEBA', prueba_inicio=:inicio,
                    prueba_fin=:fin, periodo_fin=null, cancelada=false, prueba_por=:usuario, actualizada_en=:ahora
                where negocio_id=:negocio
                """).setParameter("inicio", ahora).setParameter("fin", fin).setParameter("usuario", propietario)
                .setParameter("ahora", ahora).setParameter("negocio", negocioId).executeUpdate();
        auditar(actor.id(), "INICIAR_PRUEBA", negocioId);
        return consultar(negocioId);
    }

    /**
     * Cambia el plan guardado sin iniciar un cobro y audita la operación.
     * Serializa el conteo bajo RLS con altas/reactivaciones: cupo 141414 antes de suscripción.
     * @param negocioId negocio administrado
     * @param plan nuevo plan
     * @param actor administrador global revalidado
     * @return estado comercial actualizado
     * @throws NegocioException con 403 sin permiso, 404 si falta negocio/suscripción o 422
     * si los activos exceden el mínimo entre cupo del negocio y nuevo plan; no conserva cambios parciales
     */
    @Transactional(propagation = Propagation.NEVER)
    public SuscripcionDto cambiarPlan(long negocioId, Plan plan, UsuarioAutenticado actor) {
        exigirPlataforma(actor);
        Objects.requireNonNull(plan);
        return enNegocio(negocioId, () -> cambiarPlanEnNegocio(negocioId, plan, actor));
    }

    private SuscripcionDto cambiarPlanEnNegocio(long negocioId, Plan plan, UsuarioAutenticado actor) {
        barberos.bloquearLimiteActivos(negocioId);
        bloquear(negocioId);
        exigirCupo(negocioId, plan);
        Instant ahora = clock.instant();
        entidades.createNativeQuery("update suscripcion set plan=:plan, actualizada_en=:ahora where negocio_id=:negocio")
                .setParameter("plan", plan.name()).setParameter("ahora", ahora).setParameter("negocio", negocioId)
                .executeUpdate();
        auditar(actor.id(), "CAMBIAR_PLAN", negocioId);
        return consultar(negocioId);
    }

    /**
     * Registra el pago calculado por catálogo y extiende el periodo con meses de calendario del negocio.
     * Toma cupo 141414 antes de suscripción y comprueba el nuevo límite bajo RLS antes del pago y auditoría.
     * @param negocioId negocio cubierto por el pago
     * @param datos plan, meses y referencia validados por MVC
     * @param actor administrador global que concilió el pago
     * @return estado actualizado y reactivado
     * @throws NegocioException con 403 sin permiso, 404 si falta el negocio/suscripción o 409 si el plan no se
     * puede cobrar según la matriz comercial; 422 si los activos exceden el cupo efectivo; revierte todo el pago
     */
    @Transactional(propagation = Propagation.NEVER)
    public SuscripcionDto registrarPago(long negocioId, RegistrarPagoDto datos, UsuarioAutenticado actor) {
        exigirPlataforma(actor);
        if (!datos.plan().vendible()) {
            throw new NegocioException(ErrorCodigo.CONFLICTO, "El plan Pro aún no está disponible para cobro.");
        }
        return enNegocio(negocioId, () -> registrarPagoEnNegocio(negocioId, datos, actor));
    }

    private SuscripcionDto registrarPagoEnNegocio(long negocioId, RegistrarPagoDto datos, UsuarioAutenticado actor) {
        barberos.bloquearLimiteActivos(negocioId);
        var actual = bloquear(negocioId);
        exigirCupo(negocioId, datos.plan());
        Instant ahora = clock.instant();
        Instant inicio = actual.periodoFin != null && ahora.isBefore(actual.periodoFin)
                ? actual.periodoFin : ahora;
        Instant fin = SuscripcionEstado.finDePago(ahora, actual.periodoFin, datos.meses(),
                ZoneId.of(actual.zonaHoraria));
        int monto = Math.multiplyExact(datos.plan().precioCentimos(), datos.meses());
        var id = entidades.createNativeQuery("""
                insert into pago_suscripcion
                    (negocio_id,plan,meses,monto_centimos,moneda,periodo_inicio,periodo_fin,medio,referencia,registrado_por,registrado_en)
                values (:negocio,:plan,:meses,:monto,'PEN',:inicio,:fin,:medio,:referencia,:actor,:ahora)
                """).setParameter("negocio", negocioId).setParameter("plan", datos.plan().name())
                .setParameter("meses", datos.meses()).setParameter("monto", monto).setParameter("inicio", inicio)
                .setParameter("fin", fin).setParameter("medio", datos.medio())
                .setParameter("referencia", datos.referencia()).setParameter("actor", actor.id())
                .setParameter("ahora", ahora).executeUpdate();
        entidades.createNativeQuery("""
                update suscripcion set plan=:plan, modalidad='PAGADA', periodo_fin=:fin,
                    prueba_inicio=null, prueba_fin=null, cancelada=false, actualizada_en=:ahora
                where negocio_id=:negocio
                """).setParameter("plan", datos.plan().name()).setParameter("fin", fin)
                .setParameter("ahora", ahora).setParameter("negocio", negocioId).executeUpdate();
        auditar(actor.id(), "REGISTRAR_PAGO", negocioId);
        return consultar(negocioId);
    }

    /**
     * Marca no renovación de manera idempotente, disponible solo para el propietario del negocio.
     * @param negocioId negocio derivado del contexto canónico
     * @param actor identidad autenticada en el negocio
     * @throws NegocioException con 403 si no es propietario, o 404 para negocio/suscripción ausente
     */
    @Transactional
    public void cancelar(long negocioId, UsuarioAutenticado actor) {
        if (actor == null || actor.rolNegocio().filter(r -> r == RolNegocio.PROPIETARIO).isEmpty()) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO, "Solo el propietario puede cancelar la renovación.");
        }
        var actual = bloquear(negocioId);
        if (!actual.cancelada) {
            entidades.createNativeQuery("update suscripcion set cancelada=true, actualizada_en=:ahora where negocio_id=:negocio")
                    .setParameter("ahora", clock.instant()).setParameter("negocio", negocioId).executeUpdate();
        }
    }

    /**
     * Crea la modalidad piloto de un negocio nuevo dentro de la transacción que creó el negocio.
     * @param negocioId identificador recién insertado por plataforma o alta del dueño
     * @param ahora instante de creación del servicio
     */
    @Transactional
    public void crearPiloto(long negocioId, Instant ahora) {
        entidades.createNativeQuery("""
                insert into suscripcion (negocio_id,plan,modalidad,creada_en,actualizada_en)
                values (:negocio,'PRO','PILOTO',:ahora,:ahora)
                on conflict (negocio_id) do nothing
                """).setParameter("negocio", negocioId).setParameter("ahora", ahora).executeUpdate();
    }

    /**
     * Comprueba inclusión de una función mediante el plan persistido, sin confiar en el cliente.
     * @param negocioId negocio explicitado por la ruta
     * @param funcion funcionalidad evaluada
     * @return true si el plan contiene la función
     */
    @Transactional(readOnly = true)
    public boolean incluye(long negocioId, Funcion funcion) {
        return leer(negocioId).plan.funciones().contains(funcion);
    }

    /**
     * Obtiene el cupo del catálogo sin reemplazar el límite propio almacenado en el negocio.
     * @param negocioId negocio actual de la operación
     * @return cupo establecido por el plan
     */
    @Transactional(readOnly = true)
    public int limiteBarberos(long negocioId) { return leer(negocioId).plan.limiteBarberos(); }

    /**
     * Evalúa el estado efectivo para bloquear escrituras de negocio ya vencido.
     * @param negocioId negocio actual de la operación
     * @return false únicamente para VENCIDA
     */
    @Transactional(readOnly = true)
    public boolean operativa(long negocioId) { return dto(leer(negocioId)).operativa(); }

    /**
     * Expone los parámetros de catálogo para el endpoint público de precios.
     * @return catálogo determinista de planes, precios, funciones y topes
     */
    public List<PlanDto> catalogo() {
        List<PlanDto> resultado = new ArrayList<>();
        for (Plan plan : Plan.values()) {
            var funciones = java.util.Arrays.stream(Funcion.values()).filter(plan.funciones()::contains)
                    .map(Enum::name).toList();
            resultado.add(new PlanDto(plan, plan == Plan.PLUS ? "Plus" : "Pro", plan.precioCentimos(),
                    "PEN", plan.limiteBarberos(), funciones));
        }
        return List.copyOf(resultado);
    }

    /**
     * Duración de prueba publicada por el catálogo.
     * @return días de 24 horas configurados
     */
    public int diasPrueba() { return diasPrueba; }

    /**
     * Estado del registro público según configuración por perfil.
     * @return si el alta pública está habilitada
     */
    public boolean registroAbierto() {
        return registroAbierto;
    }

    /**
     * Calcula el estado efectivo a partir de columnas ya leídas, sin otra consulta (listado de plataforma).
     * @param modalidad modalidad guardada en {@code suscripcion}
     * @param pruebaFin fin de la prueba leído de la base, en cualquier tipo temporal de JDBC, o {@code null}
     * @param periodoFin fin del periodo pagado leído de la base, o {@code null}
     * @return estado vigente según el Clock y los días de gracia configurados
     */
    public EstadoSuscripcion estadoDe(Modalidad modalidad, Object pruebaFin, Object periodoFin) {
        return SuscripcionEstado.calcular(modalidad, instante(pruebaFin), instante(periodoFin), clock.instant(),
                diasGracia);
    }

    /**
     * Convierte un valor temporal de una consulta nativa en un instante absoluto.
     * @param valor {@code Instant}, {@code Timestamp} u {@code OffsetDateTime} leído de la base, o {@code null}
     * @return el instante equivalente, o {@code null}
     */
    public Instant instanteDe(Object valor) { return instante(valor); }

    private SuscripcionDto enNegocio(long negocioId, Supplier<SuscripcionDto> accion) {
        // La autorización global precede a este ámbito, como en la exportación de plataforma.
        // El id llega de la ruta: fuera del rango de negocio.id (int4 positivo, V100) es un negocio
        // inexistente y responde 404 antes de fijar RLS o tomar cerrojos (Gemini g181).
        // NEVER en los métodos públicos hace fallar en seguida a un llamador con transacción abierta.
        if (negocioId < 1 || negocioId > Integer.MAX_VALUE) throw noEncontrado();
        return ejecutor.ejecutar(negocioId, () -> transaccion.execute(tx -> accion.get()));
    }

    private void exigirCupo(long negocioId, Plan plan) {
        int limiteNegocio = ((Number) entidades.createNativeQuery(
                "select limite_barberos_activos from negocio where id=:negocio", Integer.class)
                .setParameter("negocio", negocioId).getSingleResult()).intValue();
        int limite = Math.min(limiteNegocio, plan.limiteBarberos());
        if (barberos.countByActivoTrue(negocioId) > limite) {
            throw new NegocioException(ErrorCodigo.LIMITE_BARBEROS_ACTIVOS,
                    "Desactive barberos hasta dejar " + limite + " activos antes de cambiar al plan " + plan + ".");
        }
    }

    private Registro leer(long negocioId) {
        var filas = entidades.createNativeQuery("""
                select s.plan,s.modalidad,s.prueba_inicio,s.prueba_fin,s.periodo_fin,s.cancelada,
                    s.prueba_por,s.creada_en,s.actualizada_en,n.zona_horaria
                from suscripcion s join negocio n on n.id=s.negocio_id where s.negocio_id=:negocio
                """, Object[].class).setParameter("negocio", negocioId).getResultList();
        if (filas.isEmpty()) throw noEncontrado();
        return desde((Object[]) filas.getFirst());
    }

    private Registro bloquear(long negocioId) {
        var filas = entidades.createNativeQuery("""
                select s.plan,s.modalidad,s.prueba_inicio,s.prueba_fin,s.periodo_fin,s.cancelada,
                    s.prueba_por,s.creada_en,s.actualizada_en,n.zona_horaria
                from suscripcion s join negocio n on n.id=s.negocio_id
                where s.negocio_id=:negocio for update of s
                """, Object[].class).setParameter("negocio", negocioId).getResultList();
        if (filas.isEmpty()) throw noEncontrado();
        return desde((Object[]) filas.getFirst());
    }

    private Registro desde(Object[] f) {
        return new Registro(Plan.valueOf((String) f[0]), Modalidad.valueOf((String) f[1]),
                instante(f[2]), instante(f[3]), instante(f[4]), (Boolean) f[5],
                f[6] == null ? null : ((Number) f[6]).longValue(), instante(f[7]), instante(f[8]), (String) f[9]);
    }

    private SuscripcionDto dto(Registro registro) {
        Instant ahora = clock.instant();
        var estado = SuscripcionEstado.calcular(registro.modalidad, registro.pruebaFin,
                registro.periodoFin, ahora, diasGracia);
        Instant graciaFin = registro.modalidad == Modalidad.PAGADA && registro.periodoFin != null
                ? registro.periodoFin.plus(Duration.ofDays(diasGracia)) : null;
        Instant limite = switch (estado) {
            case EN_PRUEBA -> registro.pruebaFin;
            case ACTIVA -> registro.periodoFin;
            case EN_GRACIA -> graciaFin;
            case PILOTO, VENCIDA -> null;
        };
        Integer restantes = estado == EstadoSuscripcion.PILOTO ? null
                : limite == null ? 0 : SuscripcionEstado.diasRestantes(limite, ahora);
        return new SuscripcionDto(registro.plan, registro.modalidad, estado, estado != EstadoSuscripcion.VENCIDA,
                fecha(registro.pruebaFin), fecha(registro.periodoFin), fecha(graciaFin), registro.cancelada,
                restantes, registro.plan.limiteBarberos(),
                java.util.Arrays.stream(Funcion.values()).filter(registro.plan.funciones()::contains).toList());
    }

    private PagoSuscripcionDto pago(Object[] f) {
        return new PagoSuscripcionDto(((Number) f[0]).longValue(), Plan.valueOf((String) f[1]),
                ((Number) f[2]).intValue(), ((Number) f[3]).intValue(), (String) f[4],
                TiempoNegocio.aLima(instante(f[5])), TiempoNegocio.aLima(instante(f[6])), (String) f[7],
                (String) f[8], TiempoNegocio.aLima(instante(f[9])));
    }

    private OffsetDateTime fecha(Instant valor) { return valor == null ? null : TiempoNegocio.aLima(valor); }

    private Instant instante(Object valor) {
        if (valor == null) return null;
        if (valor instanceof Instant instant) return instant;
        if (valor instanceof OffsetDateTime fecha) return fecha.toInstant();
        if (valor instanceof Timestamp fecha) return fecha.toInstant();
        throw new IllegalStateException("Tipo temporal no soportado por la consulta de suscripción.");
    }

    private void auditar(long actor, String accion, long negocioId) {
        entidades.createNativeQuery("""
                insert into auditoria_plataforma(actor_id,accion,negocio_id,objetivo_id,creado_en)
                values (:actor,:accion,:negocio,null,:ahora)
                """).setParameter("actor", actor).setParameter("accion", accion).setParameter("negocio", negocioId)
                .setParameter("ahora", clock.instant()).executeUpdate();
    }

    private void exigirPlataforma(UsuarioAutenticado actor) {
        if (actor == null || actor.rolPlataforma() != RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO, "Se requiere administración de plataforma.");
        }
    }

    private NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No se encontró la suscripción del negocio.");
    }

    private NegocioException pruebaYaUsada() {
        return new NegocioException(ErrorCodigo.PRUEBA_YA_USADA, "La cuenta ya utilizó una prueba.");
    }

    private record Registro(Plan plan, Modalidad modalidad, Instant pruebaInicio, Instant pruebaFin,
            Instant periodoFin, boolean cancelada, Long pruebaPor, Instant creadaEn,
            Instant actualizadaEn, String zonaHoraria) { }
}
