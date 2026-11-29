package pe.barberturno.billing;

/**
 * Funcionalidades que se autorizan según el plan vigente del negocio.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public enum Funcion {
    /** Reserva desde la página pública del negocio. */
    RESERVAS_WEB,
    /** Agenda operativa. */
    AGENDA,
    /** Consulta y gestión de fichas de clientes. */
    CLIENTES,
    /** Reportes de actividad. */
    REPORTES,
    /** Exportación del reporte a Excel. */
    EXPORTAR_EXCEL,
    /** Gestión del equipo e invitaciones. */
    EQUIPO,
    /** Conexión del canal de WhatsApp. */
    WHATSAPP
}
