package pe.barberturno.billing;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.auth.PoliticaPassword;
import pe.barberturno.billing.dto.NegocioRegistradoDto;
import pe.barberturno.billing.dto.NuevoNegocioDto;
import pe.barberturno.billing.dto.RegistroNegocioDto;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Crea la cuenta opcional, negocio, membresía y prueba en una única transacción.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class RegistroNegocioService {
    private final pe.barberturno.common.security.LimitadorRegistro limitador;
    private final EntityManager entidades;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final int diasPrueba;
    private final boolean registroAbierto;
    private final PoliticaPassword politicaPassword = new PoliticaPassword();

    /**
     * Recibe acceso global, cifrado, reloj y las propiedades comerciales.
     * @param entidades consultas de plataforma transaccionales
     * @param usuarios bloqueo de la identidad antes de verificar pruebas previas
     * @param passwords codificador BCrypt compartido por autenticación
     * @param clock fuente única de instantes
     * @param diasPrueba duración de la prueba en días de 24 horas
     * @param registroAbierto bandera para habilitar altas públicas y autenticadas
     * @param limitador límite de intentos de registro por correo y por cuenta (V2-DA-155)
     */
    public RegistroNegocioService(EntityManager entidades, UsuarioRepository usuarios, PasswordEncoder passwords,
            Clock clock, @org.springframework.beans.factory.annotation.Value("${barberturno.saas.dias-prueba:7}") int diasPrueba,
            @org.springframework.beans.factory.annotation.Value("${barberturno.saas.registro-abierto:false}") boolean registroAbierto,
            pe.barberturno.common.security.LimitadorRegistro limitador) {
        this.limitador = limitador;
        this.entidades = entidades;
        this.usuarios = usuarios;
        this.passwords = passwords;
        this.clock = clock;
        this.diasPrueba = diasPrueba;
        this.registroAbierto = registroAbierto;
    }

    /**
     * Registra al dueño sin ficha de cliente y devuelve la cuenta para emitir su sesión.
     * La creación completa o se confirma íntegra, o se revierte ante cualquier conflicto.
     * @param datos identidad y negocio validados por MVC
     * @return respuesta de negocio y usuario persistido para la cookie de sesión
     * @throws NegocioException con 409 si registro cerrado, correo/slug duplicado o prueba consumida;
     * con 400 si contraseña o aceptación no cumplen la política
     */
    @Transactional
    public Alta registrar(RegistroNegocioDto datos) {
        exigirRegistroAbierto();
        limitador.comprobarCorreo(datos.correo());
        validarPassword(datos.password());
        Instant ahora = clock.instant();
        String correo = datos.correo().toLowerCase(Locale.ROOT);
        var ids = entidades.createNativeQuery("""
                insert into usuario (nombre,correo,telefono,password_hash,rol,privacidad_aceptada_en,creado_en,actualizado_en)
                values (:nombre,:correo,:telefono,:password,'ADMIN',:ahora,:ahora,:ahora)
                on conflict (correo) do nothing returning id
                """, Long.class).setParameter("nombre", datos.nombre()).setParameter("correo", correo)
                .setParameter("telefono", datos.telefono()).setParameter("password", passwords.encode(datos.password()))
                .setParameter("ahora", ahora).getResultList();
        if (ids.isEmpty()) throw correoDuplicado();
        long usuarioId = ((Number) ids.getFirst()).longValue();
        Usuario usuario = usuarios.bloquearPorId(usuarioId).orElseThrow(this::noEncontrado);
        comprobarPruebaDisponible(usuarioId);
        NegocioRegistradoDto negocio = crear(datos.nombreNegocio(), datos.slug(), usuarioId, ahora);
        return new Alta(negocio, usuario);
    }

    /**
     * Crea un negocio desde la cuenta autenticada, bloqueándola antes de comprobar el uso de prueba.
     * @param datos nombre y slug validados del nuevo negocio
     * @param actor identidad de la sesión revalidada
     * @return información del negocio creado
     * @throws NegocioException con 409 si registro cerrado, prueba consumida o slug duplicado
     */
    @Transactional
    public NegocioRegistradoDto crear(NuevoNegocioDto datos, UsuarioAutenticado actor) {
        exigirRegistroAbierto();
        if (actor == null) throw new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida.");
        limitador.comprobarCuenta(actor.id());
        Usuario usuario = usuarios.bloquearPorId(actor.id()).filter(Usuario::isActivo)
                .orElseThrow(() -> new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida."));
        comprobarPruebaDisponible(usuario.getId());
        return crear(datos.nombreNegocio(), datos.slug(), usuario.getId(), clock.instant());
    }

    private NegocioRegistradoDto crear(String nombre, String slug, long usuarioId, Instant ahora) {
        var ids = entidades.createNativeQuery("""
                insert into negocio(slug,nombre,creado_en,actualizado_en) values (:slug,:nombre,:ahora,:ahora)
                on conflict (slug) do nothing returning id
                """, Long.class).setParameter("slug", slug).setParameter("nombre", nombre)
                .setParameter("ahora", ahora).getResultList();
        if (ids.isEmpty()) throw new NegocioException(ErrorCodigo.SLUG_DUPLICADO, "El slug ya está registrado.");
        long negocioId = ((Number) ids.getFirst()).longValue();
        entidades.createNativeQuery("""
                insert into membresia (negocio_id,usuario_id,rol,estado,creado_en,actualizado_en)
                values (:negocio,:usuario,'PROPIETARIO','ACTIVA',:ahora,:ahora)
                """).setParameter("negocio", negocioId).setParameter("usuario", usuarioId)
                .setParameter("ahora", ahora).executeUpdate();
        Instant fin = ahora.plus(Duration.ofDays(diasPrueba));
        int cambiadas = entidades.createNativeQuery("""
                update suscripcion set plan='PLUS', modalidad='PRUEBA', prueba_inicio=:inicio, prueba_fin=:fin,
                    prueba_por=:usuario, actualizada_en=:ahora
                where negocio_id=:negocio and modalidad='PILOTO'
                """).setParameter("negocio", negocioId).setParameter("inicio", ahora).setParameter("fin", fin)
                .setParameter("usuario", usuarioId).setParameter("ahora", ahora).executeUpdate();
        // El disparador negocio_suscripcion_inicial (V121) creó la fila PILOTO al insertar el negocio.
        if (cambiadas != 1) throw new IllegalStateException("El negocio recién creado no tiene su suscripción inicial.");
        return new NegocioRegistradoDto(slug, nombre, TiempoNegocio.aLima(fin));
    }

    private void comprobarPruebaDisponible(long usuarioId) {
        boolean usada = !entidades.createNativeQuery("""
                select negocio_id from suscripcion where prueba_por=:usuario
                """, Long.class).setParameter("usuario", usuarioId).getResultList().isEmpty();
        if (usada) throw new NegocioException(ErrorCodigo.PRUEBA_YA_USADA,
                "La cuenta ya utilizó una prueba.");
    }

    private void validarPassword(String password) {
        if (!politicaPassword.validar(password).isEmpty()) {
            throw new NegocioException(ErrorCodigo.VALIDACION,
                    "La contraseña debe tener de 8 a 72 caracteres, máximo 72 bytes UTF-8, una letra y un dígito.");
        }
    }

    private void exigirRegistroAbierto() {
        if (!registroAbierto) throw new NegocioException(ErrorCodigo.REGISTRO_CERRADO,
                "El registro de negocios está cerrado.");
    }

    private NegocioException correoDuplicado() {
        return new NegocioException(ErrorCodigo.CORREO_DUPLICADO, "El correo ya está registrado.");
    }

    private NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No se encontró la cuenta.");
    }

    record Alta(NegocioRegistradoDto negocio, Usuario usuario) { }
}
