package pe.barberturno.common.config;

/**
 * Nombre comercial visible del producto en los textos del servidor (Excel, mensajes del bot).
 * Es la contraparte de {@code MARCA} del frontend ({@code frontend/src/app/core/marca/marca.ts}); el comprobador
 * {@code frontend/tools/comprobar-marca.mjs} exige que ambos coincidan (V2-DA-150). Los identificadores técnicos
 * (paquete {@code pe.barberturno}, bases y roles) no cambian con la marca (V2-DA-151).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public final class Marca {
    /** Nombre comercial definitivo, elegido por el responsable el 30/11/2026 (D-SAAS-1). */
    public static final String NOMBRE = "BarberIA";

    private Marca() { }
}
