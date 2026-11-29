package pe.barberturno.billing;

/**
 * Origen del periodo comercial de una suscripción.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public enum Modalidad {
    /** Acceso piloto sin fecha de vencimiento. */
    PILOTO,
    /** Acceso promocional de duración fijada al iniciar. */
    PRUEBA,
    /** Periodo adquirido mediante pago manual registrado. */
    PAGADA
}
