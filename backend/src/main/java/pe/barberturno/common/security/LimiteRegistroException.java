package pe.barberturno.common.security;

import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;

/**
 * Rechazo de negocio cuando se supera un límite de intentos de registro (V2-DA-155).
 * Transporta los segundos restantes de la ventana vigente para emitir la cabecera {@code Retry-After}
 * junto con el estado HTTP 429 {@link ErrorCodigo#DEMASIADOS_INTENTOS}, sin revelar qué capa saltó
 * ni si el correo existe.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class LimiteRegistroException extends NegocioException {

    /** Mensaje público uniforme para todas las capas del limitador de registro. */
    public static final String MENSAJE = "Demasiados intentos. Vuelva a intentarlo más tarde.";

    /** Segundos enteros positivos restantes para poder reintentar la operación. */
    private final long segundosEspera;

    /**
     * Construye el rechazo con el mensaje público uniforme y los segundos restantes hasta el vencimiento.
     *
     * @param segundosEspera segundos restantes de la ventana vigente; se normaliza como mínimo a 1
     */
    public LimiteRegistroException(long segundosEspera) {
        this(segundosEspera, MENSAJE);
    }

    /**
     * Construye el rechazo con un detalle público explícito y los segundos restantes hasta el vencimiento.
     *
     * @param segundosEspera segundos restantes de la ventana vigente; se normaliza como mínimo a 1
     * @param detalle mensaje público sin datos sensibles ni indicación de la capa
     * @throws NullPointerException si {@code detalle} es nulo
     */
    public LimiteRegistroException(long segundosEspera, String detalle) {
        super(ErrorCodigo.DEMASIADOS_INTENTOS, detalle);
        this.segundosEspera = Math.max(1L, segundosEspera);
    }

    /**
     * Devuelve la cantidad de segundos que el cliente debe esperar antes de volver a intentarlo.
     *
     * @return segundos enteros positivos para la cabecera {@code Retry-After}
     */
    public long segundosEspera() {
        return segundosEspera;
    }
}
