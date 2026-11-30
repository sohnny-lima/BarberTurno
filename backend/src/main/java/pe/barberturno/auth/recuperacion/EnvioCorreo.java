package pe.barberturno.auth.recuperacion;

/**
 * Transporte de texto plano para los mensajes de recuperación.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public interface EnvioCorreo {
    /**
     * Entrega un mensaje sin HTML, píxeles de seguimiento ni cabeceras personalizadas.
     * @param destinatario dirección de la cuenta activa
     * @param asunto asunto no sensible del mensaje
     * @param texto contenido de texto plano, que puede contener el enlace de uso único
     */
    void enviar(String destinatario, String asunto, String texto);

    /**
     * Indica si este envío entrega correos de verdad (SMTP o buzón local de desarrollo); la interfaz solo ofrece
     * la recuperación por correo cuando es así, para no anunciar una opción que no funciona.
     * @return {@code true} salvo en la implementación sin configurar
     */
    default boolean disponible() {
        return true;
    }
}
