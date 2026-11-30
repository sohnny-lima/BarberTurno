package pe.barberturno.auth.recuperacion;

/**
 * Datos efímeros para construir el correo después de confirmar la transacción solicitante.
 * El token en claro solo vive durante el envío y nunca se persiste ni se registra.
 * @param destinatario correo normalizado de la cuenta
 * @param token capacidad aleatoria de un solo uso, no apta para registro
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record EnvioRecuperacionEvent(String destinatario, String token) {
    /**
     * Evita que la representación automática de un record revele destinatario o token en diagnósticos.
     * @return descripción redactada del evento
     */
    @Override
    public String toString() {
        return "EnvioRecuperacionEvent[destinatario=redactado, token=redactado]";
    }
}
