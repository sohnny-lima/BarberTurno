package pe.barberturno.billing;

/**
 * Estado efectivo calculado al leer la suscripción usando el reloj del servidor.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public enum EstadoSuscripcion {
    /** Negocio incorporado por la plataforma, sin cuenta atrás. */
    PILOTO,
    /** Dentro del periodo de prueba. */
    EN_PRUEBA,
    /** Dentro de un periodo pagado. */
    ACTIVA,
    /** Periodo pagado vencido hace menos de los días de gracia: sigue operativa, con aviso de pago pendiente. */
    EN_GRACIA,
    /** Sin periodo operativo vigente. */
    VENCIDA
}
