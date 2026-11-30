package pe.barberturno.billing;

import java.util.Set;

/**
 * Catálogo comercial único de planes de negocio, en céntimos de PEN por mes.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public enum Plan {
    /** Plan disponible para venta con todas las funciones implementadas salvo WhatsApp. */
    PLUS(4000, 5, true, Set.of(Funcion.RESERVAS_WEB, Funcion.AGENDA, Funcion.CLIENTES, Funcion.REPORTES,
            Funcion.EXPORTAR_EXCEL, Funcion.EQUIPO)),
    /** Plan con más capacidad; WhatsApp queda sujeto a su habilitación de producción. */
    PRO(7990, 15, false, Set.of(Funcion.values()));

    private final int precioCentimos;
    private final int limiteBarberos;
    private final boolean vendible;
    private final Set<Funcion> funciones;

    Plan(int precioCentimos, int limiteBarberos, boolean vendible, Set<Funcion> funciones) {
        this.precioCentimos = precioCentimos;
        this.limiteBarberos = limiteBarberos;
        this.vendible = vendible;
        this.funciones = Set.copyOf(funciones);
    }

    /**
     * Precio mensual publicado, con IGV incluido según la matriz comercial.
     * @return precio mensual en céntimos de sol peruano
     */
    public int precioCentimos() { return precioCentimos; }

    /**
     * Tope del plan que se combina con el límite configurado por el negocio.
     * @return máximo de barberos activos admitido por el plan
     */
    public int limiteBarberos() { return limiteBarberos; }

    /**
     * Indica si el plan puede cobrarse según la matriz comercial vigente.
     * @return false para Pro hasta que sus funciones anunciadas estén disponibles
     */
    public boolean vendible() { return vendible; }

    /**
     * Funciones que el servidor permite usar con este plan.
     * @return funciones incluidas en el catálogo, en orden de declaración
     */
    public Set<Funcion> funciones() { return funciones; }
}
