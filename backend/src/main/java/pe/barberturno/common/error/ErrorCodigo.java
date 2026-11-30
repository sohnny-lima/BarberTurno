package pe.barberturno.common.error;

import org.springframework.http.HttpStatus;

/**
 * Catálogo estable de errores de la API (arquitectura §6.2).
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public enum ErrorCodigo {
    /**
     * Datos inválidos; respuesta HTTP 400 según catálogo §6.2.
     */
    VALIDACION(400, "Datos inválidos"),
    /**
     * Jornada inválida; respuesta HTTP 400 según catálogo §6.2.
     */
    JORNADA_INVALIDA(400, "Jornada inválida"),
    /**
     * Intervalo inválido; respuesta HTTP 400 según catálogo §6.2.
     */
    INTERVALO_INVALIDO(400, "Intervalo inválido"),
    /**
     * Rango de fechas inválido; respuesta HTTP 400 según catálogo §6.2.
     */
    RANGO_FECHAS_INVALIDO(400, "Rango de fechas inválido"),
    /**
     * Sesión requerida; respuesta HTTP 401 según catálogo §6.2.
     */
    NO_AUTENTICADO(401, "Sesión requerida"),
    /**
     * Credenciales inválidas; respuesta HTTP 401 según catálogo §6.2.
     */
    CREDENCIALES_INVALIDAS(401, "Credenciales inválidas"),
    /**
     * Cuenta bloqueada temporalmente; respuesta HTTP 401 según catálogo §6.2.
     */
    CUENTA_BLOQUEADA_TEMPORALMENTE(401, "Cuenta bloqueada temporalmente"),
    /**
     * Acceso denegado; respuesta HTTP 403 según catálogo §6.2.
     */
    PROHIBIDO(403, "Acceso denegado"),
    /**
     * Cambio de contraseña requerido; respuesta HTTP 403 según catálogo §6.2.
     */
    CAMBIO_PASSWORD_REQUERIDO(403, "Cambio de contraseña requerido"),
    /**
     * Recurso no encontrado; respuesta HTTP 404 según catálogo §6.2.
     */
    NO_ENCONTRADO(404, "Recurso no encontrado"),
    /**
     * Correo ya registrado; respuesta HTTP 409 según catálogo §6.2.
     */
    CORREO_DUPLICADO(409, "Correo ya registrado"),
    /** Cambio global reservado a la plataforma por pertenencias activas en otros negocios. */
    IDENTIDAD_COMPARTIDA(409, "Identidad compartida"),
    /** Identificador público de negocio ya ocupado, sin distinguir datos personales. */
    SLUG_DUPLICADO(409, "Slug ya registrado"),
    /** Escritura de negocio suspendido rechazada según V2-DA-38. */
    NEGOCIO_SUSPENDIDO(409, "Negocio suspendido"),
    /** La suscripción venció y la operación solicitada modificaría datos del negocio. */
    SUSCRIPCION_VENCIDA(409, "Suscripción vencida"),
    /** El plan vigente no incluye la función solicitada. */
    FUNCION_NO_INCLUIDA(409, "Función no incluida"),
    /** El registro comercial está deshabilitado por configuración. */
    REGISTRO_CERRADO(409, "Registro cerrado"),
    /** La cuenta ya consumió su única prueba comercial. */
    PRUEBA_YA_USADA(409, "Prueba ya utilizada"),
    /** El número de WhatsApp ya está registrado en otro negocio (V2-RN-07, V2-DA-56). */
    NUMERO_WHATSAPP_EN_USO(409, "Número de WhatsApp en uso"),
    /** La invitación no reemplaza una membresía activa. */
    YA_ES_MIEMBRO(409, "Ya es miembro"),
    /** Capacidad conocida caducada, revocada o consumida (V2-DA-46). */
    INVITACION_NO_VIGENTE(409, "Invitación no vigente"),
    /** El correo autenticado no coincide con el de la capacidad presentada; nunca revela cuál es. */
    INVITACION_OTRA_CUENTA(403, "Invitación para otra cuenta"),
    /** La operación dejaría el negocio sin propietario con cuenta activa. */
    ULTIMO_PROPIETARIO(409, "Último propietario"),
    /**
     * Nombre ya registrado; respuesta HTTP 409 según catálogo §6.2.
     */
    NOMBRE_DUPLICADO(409, "Nombre ya registrado"),
    /**
     * Franja no disponible; respuesta HTTP 409 según catálogo §6.2.
     */
    FRANJA_NO_DISPONIBLE(409, "Franja no disponible"),
    /**
     * Cliente con reserva solapada; respuesta HTTP 409 según catálogo §6.2.
     */
    CLIENTE_CON_RESERVA_SOLAPADA(409, "Cliente con reserva solapada"),
    /**
     * Conflicto con reservas; respuesta HTTP 409 según catálogo §6.2.
     */
    CONFLICTO_CON_RESERVAS(409, "Conflicto con reservas"),
    /**
     * Transición inválida; respuesta HTTP 409 según catálogo §6.2.
     */
    TRANSICION_INVALIDA(409, "Transición inválida"),
    /**
     * Versión desactualizada; respuesta HTTP 409 según catálogo §6.2.
     */
    VERSION_DESACTUALIZADA(409, "Versión desactualizada"),
    /**
     * Fuera de la política de cambios; respuesta HTTP 422 según catálogo §6.2.
     */
    FUERA_DE_POLITICA(422, "Fuera de la política de cambios"),
    /**
     * Motivo requerido; respuesta HTTP 422 según catálogo §6.2.
     */
    MOTIVO_REQUERIDO(422, "Motivo requerido"),
    /**
     * Fuera del horario; respuesta HTTP 422 según catálogo §6.2.
     */
    FUERA_DE_HORARIO(422, "Fuera del horario"),
    /**
     * Fuera del horizonte de reservas; respuesta HTTP 422 según catálogo §6.2.
     */
    FUERA_DE_HORIZONTE(422, "Fuera del horizonte de reservas"),
    /**
     * Inicio en el pasado; respuesta HTTP 422 según catálogo §6.2.
     */
    INICIO_EN_PASADO(422, "Inicio en el pasado"),
    /**
     * Recurso inactivo; respuesta HTTP 422 según catálogo §6.2.
     */
    RECURSO_INACTIVO(422, "Recurso inactivo"),
    /**
     * Límite de reservas activas; respuesta HTTP 422 según catálogo §6.2.
     */
    LIMITE_RESERVAS_ACTIVAS(422, "Límite de reservas activas"),
    /**
     * Límite de barberos activos; respuesta HTTP 422 según catálogo §6.2.
     */
    LIMITE_BARBEROS_ACTIVOS(422, "Límite de barberos activos"),
    /**
     * Fuera de la ventana de atención; respuesta HTTP 422 según catálogo §6.2.
     */
    FUERA_DE_VENTANA(422, "Fuera de la ventana de atención"),
    /** Identidad de proveedor externo ya vinculada a una cuenta existente (V2-DA-128). */
    IDENTIDAD_YA_VINCULADA(409, "Identidad ya vinculada"),
    /** El correo del proveedor externo no ha sido verificado (V2-DA-128). */
    CORREO_NO_VERIFICADO(422, "Correo no verificado"),
    /**
     * Enlace de recuperación inexistente, vencido o ya utilizado; respuesta HTTP 400 sin revelar la causa.
     */
    ENLACE_NO_VALIDO(400, "Enlace no válido"),
    /**
     * Conflicto de datos; respuesta HTTP 409 según catálogo §6.2.
     */
    CONFLICTO(409, "Conflicto de datos"),
    /**
     * Error interno; respuesta HTTP 500 según catálogo §6.2.
     */
    ERROR_INTERNO(500, "Error interno"),
    /**
     * Demasiados intentos de registro en la ventana vigente; respuesta HTTP 429 con {@code Retry-After} (V2-DA-155).
     */
    DEMASIADOS_INTENTOS(429, "Demasiados intentos"),
    /**
     * Recurso ocupado; respuesta HTTP 503 según catálogo §6.2.
     */
    RECURSO_OCUPADO(503, "Recurso ocupado");

    private final HttpStatus estado;
    private final String titulo;

    ErrorCodigo(int estado, String titulo) {
        this.estado = HttpStatus.valueOf(estado);
        this.titulo = titulo;
    }

    /**
     * {@return estado HTTP estable asociado al código según arquitectura §6.2} MVC y filtros lo comparten
     * para emitir la misma respuesta.
     */
    public HttpStatus estado() { return estado; }

    /** {@return título público en español de Problem Details, sin datos de petición ni detalles técnicos} */
    public String titulo() { return titulo; }
}
