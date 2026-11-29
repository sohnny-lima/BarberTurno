package pe.barberturno.billing;

import org.springframework.stereotype.Service;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;

/**
 * Aplica límites y funciones del catálogo de planes en el servidor.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class PoliticaPlan {
    private final SuscripcionService suscripciones;

    /**
     * Recibe el servicio que consulta el plan almacenado del negocio.
     * @param suscripciones fuente persistente y calculadora de suscripciones
     */
    public PoliticaPlan(SuscripcionService suscripciones) { this.suscripciones = suscripciones; }

    /**
     * Rechaza una función que el plan del negocio no incluye.
     * @param negocioId negocio obtenido de la ruta o el contexto autenticado
     * @param funcion acción funcional que se intenta ejecutar
     * @throws NegocioException con 404 si no existe el negocio, o 409 FUNCION_NO_INCLUIDA
     */
    public void exigir(long negocioId, Funcion funcion) {
        if (!suscripciones.incluye(negocioId, funcion)) {
            throw new NegocioException(ErrorCodigo.FUNCION_NO_INCLUIDA,
                    "La función no está incluida en el plan de este negocio.");
        }
    }

    /**
     * Devuelve el límite del plan guardado, incluso para negocios piloto.
     * @param negocioId negocio del contexto
     * @return máximo de barberos activos contratado
     * @throws NegocioException con 404 si el negocio no tiene suscripción
     */
    public int limiteBarberos(long negocioId) {
        return suscripciones.limiteBarberos(negocioId);
    }

    /**
     * Comprueba la vigencia del acceso para escrituras operativas.
     * @param negocioId negocio del contexto
     * @return true cuando el estado efectivo no es VENCIDA
     * @throws NegocioException con 404 si falta el negocio o su suscripción
     */
    public boolean operativa(long negocioId) { return suscripciones.operativa(negocioId); }
}
